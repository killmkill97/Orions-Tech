package dev.oriontech.neoforge.validation;

import javax.annotation.Nullable;

public interface WatchedSection {
    @Nullable SectionWatch orionstech$watch();
    void orionstech$watch(@Nullable SectionWatch watch);

    default void subscribe(long section, SectionWatch.Subscriber subscriber) {
        var watch = orionstech$watch();
        if (watch == null) {
            watch = new SectionWatch(section);
            orionstech$watch(watch);
        }
        watch.subscribe(subscriber);
    }

    default void unsubscribe(SectionWatch.Subscriber subscriber) {
        var watch = orionstech$watch();
        if (watch != null && watch.unsubscribe(subscriber)) orionstech$watch(null);
    }
}
