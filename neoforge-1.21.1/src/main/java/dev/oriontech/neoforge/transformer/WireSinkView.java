package dev.oriontech.neoforge.transformer;
import dev.gridengineering.energy.PowerEndpoint;

/** GE의 비공개 경로 레코드에서 읽기 전용 endpoint만 노출한다. */
public interface WireSinkView { PowerEndpoint orionstech$endpoint(); }
