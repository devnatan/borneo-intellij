package com.example;

import org.bukkit.plugin.java.JavaPlugin;

class Peido extends JavaPlugin {

    @Override
    public void onEnable() {
        getLogger().info("Ligou");
    }
}

public class Main {

    public static void main(String[] args) {
        Object value = org.apache.commons.lang3.ArrayFill.fill(new String[0], "aaa");
        System.out.println("ola irã: " + value);
    }
}