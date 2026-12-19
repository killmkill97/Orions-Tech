package dev.oriontech.neoforge.itempipe;

import net.minecraft.util.RandomSource;
import java.util.*;
import java.util.function.*;

/** 정렬된 우선순위 그룹에서 선택한다. P2C의 부하 조회는 유효 후보 최대 두 곳에만 한다. */
public final class ItemPipeRouting {
    public interface Target {int priority();int distance();}
    public record Selection<T>(T target,int nextCursor){}
    public static <T extends Target> Selection<T> select(List<T> targets,RobotArmSettings.Distribution algorithm,int cursor,RandomSource random,Predicate<T> accepts,ToDoubleFunction<T> load){
        for(int start=0;start<targets.size();){
            int end=start+1,priority=targets.get(start).priority();while(end<targets.size()&&targets.get(end).priority()==priority)end++;
            if(algorithm==RobotArmSettings.Distribution.P2C){
                // 부분 Fisher-Yates: 전체 목록 셔플/부하 계산 없이 두 유효 후보만 구한다.
                var swaps=new HashMap<Integer,Integer>();T first=null,second=null;int remaining=end-start;
                while(remaining>0&&second==null){int draw=random.nextInt(remaining),index=swaps.getOrDefault(draw,draw);swaps.put(draw,swaps.getOrDefault(remaining-1,remaining-1));remaining--;T target=targets.get(start+index);if(accepts.test(target)){if(first==null)first=target;else second=target;}}
                if(first!=null){T chosen=second==null||load.applyAsDouble(first)<=load.applyAsDouble(second)?first:second;return new Selection<>(chosen,cursor);}
            }else{
                int count=end-start;
                for(int offset=0;offset<count;offset++){
                    int index=switch(algorithm){case FARTHEST->end-1-offset;case ROUND_ROBIN->start+Math.floorMod(cursor+offset,count);default->start+offset;};
                    T target=targets.get(index);if(accepts.test(target))return new Selection<>(target,algorithm==RobotArmSettings.Distribution.ROUND_ROBIN?Math.floorMod(index-start+1,count):cursor);
                }
            }start=end;
        }return new Selection<>(null,cursor);
    }
    private ItemPipeRouting(){}
}
