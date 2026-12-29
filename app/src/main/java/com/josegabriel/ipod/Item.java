package com.josegabriel.ipod;

/** Uma linha do menu. */
final class Item {
    final String title;
    final String subtitle;
    final Runnable action;

    Item(String title, String subtitle, Runnable action) {
        this.title = title;
        this.subtitle = subtitle;
        this.action = action;
    }
}
