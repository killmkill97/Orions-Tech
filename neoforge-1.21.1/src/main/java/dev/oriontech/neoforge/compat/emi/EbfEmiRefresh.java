package dev.oriontech.neoforge.compat.emi;

/** EMI가 설치된 클라이언트의 서버 레시피 동기화 후에만 로드한다. */
public final class EbfEmiRefresh {
    public static void refresh(){if(dev.emi.emi.runtime.EmiReloadManager.isLoaded())dev.emi.emi.runtime.EmiReloadManager.reload();}
    private EbfEmiRefresh(){}
}
