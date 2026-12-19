package dev.oriontech.neoforge.transformer;
/** GE 송신 프로필의 전압/정격 전류를 변경 없이 읽는다. */
public interface WireSourceView {
 long orionstech$voltage();long orionstech$amps();
 boolean orionstech$demandLimited();void orionstech$demandLimited(boolean value);
}
