package dev.oriontech.neoforge.heat;

/** Heat above ambient, in millionths of one HU. Capacity is in HU per degree Celsius. */
public final class ThermalBody {
    public static final long UNIT = 1_000_000L;
    public static final double AMBIENT = 26;
    public static final double EXCHANGE_FACTOR = 100;
    public final double capacity;
    private long heat;
    long delta;
    ThermalBody root;
    double scale;

    public ThermalBody(double capacity) {
        if (!(capacity > 0) || !Double.isFinite(capacity)) throw new IllegalArgumentException("Invalid heat capacity");
        this.capacity = capacity;
    }

    public long heat() { return heat; }
    public double rise() { return heat / (UNIT * capacity); }
    public double temperature() { return AMBIENT + rise(); }
    public void setHeat(long microHu) { heat = Math.max(0, microHu); }
    void add(long amount) { heat = Math.addExact(heat, amount); }

    static double speedAt(double temperature, double normal) {
        return Math.pow(2, -Math.max(0, temperature - normal) / 30);
    }

    // Evaluate a run of identical fans from its initial heat. The capped prefix is
    // linear, then each successive fan removes a fixed fraction of the remainder.
    private long initial;
    private int fans;
    private double lastMax, lastCoefficient, lastMinimum;

    void beginCooling() { fans = 0; }

    long cool(double maximum, double coefficient, double minimum, int count) {
        if (heat == 0 || maximum <= 0 || coefficient <= 0 || count <= 0) return 0;
        if (fans == 0 || maximum != lastMax || coefficient != lastCoefficient || minimum != lastMinimum) {
            fans = 0;
            initial = heat;
            lastMax = maximum;
            lastCoefficient = coefficient;
            lastMinimum = minimum;
        }
        fans += count;
        long floor = (long)Math.ceil(Math.max(0, minimum - AMBIENT) * capacity * UNIT);
        if (heat <= floor) return 0;
        long available = initial - floor;
        double cap = maximum * UNIT;
        double fraction = Math.min(1, coefficient / capacity);
        int capped = (int)Math.clamp(Math.ceil((available - cap / fraction) / cap), 0, fans);
        double removed = capped * cap;
        if (fans > capped) {
            double share = fans - capped == 1 ? fraction : -Math.expm1((fans - capped) * Math.log1p(-fraction));
            removed += (available - removed) * share;
        }
        long after = Math.max(floor, initial - Math.round(removed));
        long actual = Math.max(0, heat - after);
        add(-actual);
        return actual;
    }

    private void reset() {
        delta = 0;
        root = this;
        scale = 1;
    }

    private ThermalBody group() {
        ThermalBody node = this;
        while (node.root != node) node = node.root;
        return root = node;
    }

    static final class Link {
        ThermalBody machine;
        final ThermalBody network;
        final double conductance;
        final int machines, hatches;
        long transfer;
        double gap;

        Link(ThermalBody network, double conductivity) {
            this(network, conductivity, 1, 1);
        }

        Link(ThermalBody network, double conductivity, int machines, int hatches) {
            this.machines = machines;
            this.hatches = hatches;
            this.network = network;
            this.conductance = conductivity * EXCHANGE_FACTOR;
        }
    }

    /** Snapshot all endpoints before applying any edge. Limit each independent group separately. */
    static void exchange(java.util.List<Link> links) {
        for (Link edge : links) {
            edge.machine.reset();
            edge.network.reset();
        }
        for (Link edge : links) {
            var a = edge.machine;
            var b = edge.network;
            double gap = a.rise() - b.rise();
            edge.gap = gap;
            double limit = 1 / (1 / a.capacity + 1 / b.capacity);
            long amount = (long)(gap * Math.min(limit, edge.conductance) * UNIT);
            edge.transfer = amount;
            // One representative body per identical group, one shared network.
            long perMachine = Math.multiplyExact(amount, edge.hatches);
            a.delta = Math.subtractExact(a.delta, perMachine);
            b.delta = Math.addExact(b.delta, Math.multiplyExact(perMachine, edge.machines));
            if (gap != 0) a.group().root = b.group();
        }
        for (Link edge : links) {
            var a = edge.machine;
            var b = edge.network;
            var group = a.group();
            if (a.delta < -a.heat) group.scale = Math.min(group.scale, a.heat / -(double)a.delta);
            if (b.delta < -b.heat) b.group().scale = Math.min(b.group().scale, b.heat / -(double)b.delta);
            double closing = (b.delta / b.capacity - a.delta / a.capacity) / UNIT;
            if (edge.gap != 0 && closing / edge.gap > 1)
                group.scale = Math.min(group.scale, edge.gap / closing);
        }
        for (Link edge : links) {
            long perMachine = (long)(edge.transfer * edge.machine.group().scale) * edge.hatches;
            edge.machine.add(-perMachine);
            edge.transfer = perMachine * edge.machines;
            edge.network.add(edge.transfer);
        }
    }
}
