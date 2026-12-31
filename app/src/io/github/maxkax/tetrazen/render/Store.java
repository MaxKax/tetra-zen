package io.github.maxkax.tetrazen.render;

public interface Store {
    boolean flag(String name, boolean fallback);

    int number(String name, int fallback);

    String text(String name, String fallback);
}
