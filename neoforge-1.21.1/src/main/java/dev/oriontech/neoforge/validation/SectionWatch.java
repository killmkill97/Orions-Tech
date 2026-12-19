package dev.oriontech.neoforge.validation;

import java.util.Arrays;

/** Owned exclusively by a loaded server section. Contains no world, chunk or BE reference. */
public final class SectionWatch {
    public interface Subscriber {
        void changed(long section, int local, boolean entityOnly);
        void invalidateSection(long section);
    }

    private final long section;
    private Subscriber first;
    private Subscriber[] others;
    private int count;

    public SectionWatch(long section) { this.section = section; }

    public void subscribe(Subscriber subscriber) {
        if (first == null) { first = subscriber; return; }
        if (first == subscriber) return;
        for (int i=0;i<count;i++) if (others[i]==subscriber) return;
        if (others == null) others = new Subscriber[2];
        else if (count==others.length) others=Arrays.copyOf(others,count*2);
        others[count++]=subscriber;
    }

    public boolean unsubscribe(Subscriber subscriber) {
        if (first==subscriber) {
            first=count==0 ? null : others[--count];
        } else {
            for (int i=0;i<count;i++) if (others[i]==subscriber) {
                others[i]=others[--count];
                break;
            }
        }
        if (others!=null && count<others.length) others[count]=null;
        if (count==0) others=null;
        return first==null;
    }

    public void changed(int x,int y,int z,boolean entityOnly) {
        int local=(y<<8)|(z<<4)|x;
        if (first!=null) first.changed(section,local,entityOnly);
        for (int i=0;i<count;i++) others[i].changed(section,local,entityOnly);
    }
    public void invalidate() {
        if(first!=null) first.invalidateSection(section);
        for(int i=0;i<count;i++) others[i].invalidateSection(section);
    }
}
