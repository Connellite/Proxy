package io.github.connellite.proxy.util.jna.binding;

import com.sun.jna.Library;
import com.sun.jna.Native;
import lombok.NonNull;

/** Each DLL is loaded independently, only when its binding is requested. */
public final class LibraryLoader<T extends Library> {

    private final String name;
    private final Class<T> type;
    private volatile T instance;

    public LibraryLoader(@NonNull String name, @NonNull Class<T> type) {
        this.name = name;
        this.type = type;
    }

    public T instance() {
        T loaded = instance;
        if (loaded == null) {
            synchronized (this) {
                loaded = instance;
                if (loaded == null) {
                    loaded = Native.load(name, type);
                    instance = loaded;
                }
            }
        }
        return loaded;
    }
}
