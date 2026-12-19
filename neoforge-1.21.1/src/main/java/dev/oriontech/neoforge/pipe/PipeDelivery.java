package dev.oriontech.neoforge.pipe;

import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;

/** 수신자가 실제 받은 양만 원본/대역폭에서 차감한다. SIMULATE만으로 소비하지 않는다. */
public final class PipeDelivery {
    private PipeDelivery() {}
    public static int transfer(int available, int remainingRate, IntUnaryOperator simulate,
                               IntUnaryOperator execute, IntConsumer debit) {
        int offered = Math.min(available, remainingRate);
        if (offered <= 0) return 0;
        int accepted = Math.max(0, Math.min(offered, simulate.applyAsInt(offered)));
        if (accepted == 0) return 0;
        int actual = Math.max(0, Math.min(accepted, execute.applyAsInt(accepted)));
        if (actual > 0) debit.accept(actual);
        return actual;
    }
}
