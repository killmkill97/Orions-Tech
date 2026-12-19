package dev.oriontech.neoforge.client.life;

import java.util.Arrays;
import java.util.Random;

/** 렌더링 API와 독립된 토러스형 B3/S23. 호출 중 배열이나 세대별 객체를 만들지 않는다. */
public final class LifeSimulation {
    public record Rules(double generations,double rise,double decay,double fade,int lowPopulation,double lowChange,int lowChangeGenerations,int injections){}
    public enum Phase { NORMAL, FADING_OUT, FADING_IN }
    private final int size;
    private byte[] alive,next;
    private final float[] brightness;
    private final long[] history;
    private final Random random;
    private int historyCount,historyCursor,quiet,attempts,grace,population;
    private double generationClock,phaseClock;
    private float gain=1;
    private Phase phase=Phase.NORMAL;
    private long generations,injections,resets;
    public LifeSimulation(int size,long seed,int historySize){
        this.size=size;alive=new byte[size*size];next=new byte[alive.length];brightness=new float[alive.length];history=new long[historySize];random=new Random(seed);randomize();
    }
    public int size(){return size;} public boolean alive(int x,int y){return alive[Math.floorMod(y,size)*size+Math.floorMod(x,size)]!=0;}
    public float brightness(int x,int y){return brightness[Math.floorMod(y,size)*size+Math.floorMod(x,size)]*gain;}
    public Phase phase(){return phase;} public int population(){return population;}
    public long generations(){return generations;} public long injections(){return injections;} public long resets(){return resets;}
    /** 초기 패턴을 교체해도 이전 잔상은 지우지 않는다. */
    public void seed(boolean[] cells){if(cells.length!=alive.length)throw new IllegalArgumentException("Wrong seed size");population=0;for(int i=0;i<alive.length;i++){alive[i]=(byte)(cells[i]?1:0);population+=alive[i];}clearHistory();}
    private void randomize(){population=0;for(int i=0;i<alive.length;i++){alive[i]=(byte)(random.nextDouble()<.32?1:0);population+=alive[i];}clearHistory();}
    private void clearHistory(){historyCount=historyCursor=quiet=0;}
    private void step(Rules rules){
        int changed=0,count=0;
        for(int y=0;y<size;y++)for(int x=0;x<size;x++){
            int n=0;for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++)if(dx!=0||dy!=0)n+=alive[Math.floorMod(y+dy,size)*size+Math.floorMod(x+dx,size)];
            int i=y*size+x;next[i]=(byte)(n==3||n==2&&alive[i]!=0?1:0);count+=next[i];if(next[i]!=alive[i])changed++;
        }
        var swap=alive;alive=next;next=swap;population=count;generations++;
        long hash=0xcbf29ce484222325L;for(byte cell:alive){hash^=cell;hash*=0x100000001b3L;}
        boolean repeat=false;for(int i=0;i<historyCount;i++)if(history[i]==hash){repeat=true;break;}
        history[historyCursor]=hash;historyCursor=(historyCursor+1)%history.length;historyCount=Math.min(history.length,historyCount+1);
        quiet=changed<=alive.length*rules.lowChange()?quiet+1:0;
        if(grace>0){grace--;return;}
        if(phase==Phase.NORMAL&&(population<=rules.lowPopulation()||repeat||quiet>=rules.lowChangeGenerations())){phase=Phase.FADING_OUT;phaseClock=0;}
        if(changed>alive.length*.03&&quiet==0&&historyCount==history.length&&!repeat)attempts=0;
    }
    public void advance(double elapsed,Rules rules){
        if(!Double.isFinite(elapsed)||elapsed<=0)return;
        // 창 이동/디버거 정지 후 수천 세대를 한 프레임에 계산하지 않는다.
        double remaining=Math.min(elapsed,2.0),period=1.0/rules.generations();int steps=0;
        while(remaining>1e-9){
            double interval=Math.min(remaining,Math.max(1e-9,period-generationClock));
            if(phase!=Phase.NORMAL)interval=Math.min(interval,Math.max(1e-9,rules.fade()-phaseClock));
            float rise=(float)Math.exp(-3*interval/rules.rise()),decay=(float)Math.exp(-3*interval/rules.decay());
            for(int i=0;i<alive.length;i++)brightness[i]=alive[i]!=0?1-(1-brightness[i])*rise:brightness[i]*decay;
            remaining-=interval;generationClock+=interval;
            if(phase!=Phase.NORMAL){phaseClock+=interval;gain=(float)(phase==Phase.FADING_OUT?1-phaseClock/rules.fade():phaseClock/rules.fade());
                if(phaseClock+1e-9>=rules.fade()){
                    if(phase==Phase.FADING_OUT){
                        if(attempts>=rules.injections()){randomize();attempts=0;resets++;}
                        else {for(int n=0;n<Math.max(24,alive.length/12);n++){int i=random.nextInt(alive.length);if(alive[i]==0){alive[i]=1;population++;}}attempts++;injections++;clearHistory();}
                        grace=16;phase=Phase.FADING_IN;gain=0;
                    }else {phase=Phase.NORMAL;gain=1;}
                    phaseClock=0;
                }
            }
            if(generationClock+1e-9>=period){generationClock=0;if(++steps<=16)step(rules);else break;}
        }
        gain=Math.max(0,Math.min(1,gain));
    }
}
