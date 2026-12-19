package dev.oriontech.neoforge.itempipe;

import net.neoforged.neoforge.items.IItemHandler;

/** 대용량 저장소는 자동화용 스택 크기와 실제 보유량이 다르다. */
public interface StockCount extends IItemHandler {
    long storedCount(int slot);
}
