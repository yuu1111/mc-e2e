package dev.mce2e.v1_10_2.shared;

import java.util.Locale;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;

public final class EntityNames {
    private EntityNames() {}

    public static String id(Entity entity) {
        if (entity instanceof EntityPlayer) {
            return "minecraft:player";
        }
        String name = EntityList.getEntityString(entity);
        return name == null ? "null" : key(name);
    }

    public static boolean registered(String id) {
        if (id.equals("minecraft:player")) {
            return true;
        }
        for (String name : EntityList.getEntityNameList()) {
            if (id.equals(key(name))) {
                return true;
            }
        }
        return false;
    }

    private static String key(String name) {
        if (name.contains(":")) {
            return name;
        }
        switch (name) {
            case "EntityHorse": return "minecraft:horse";
            case "FallingSand": return "minecraft:falling_block";
            case "FireworksRocketEntity": return "minecraft:fireworks_rocket";
            case "LavaSlime": return "minecraft:magma_cube";
            case "MinecartChest": return "minecraft:chest_minecart";
            case "MinecartCommandBlock": return "minecraft:commandblock_minecart";
            case "MinecartFurnace": return "minecraft:furnace_minecart";
            case "MinecartHopper": return "minecraft:hopper_minecart";
            case "MinecartRideable": return "minecraft:minecart";
            case "MinecartSpawner": return "minecraft:spawner_minecart";
            case "MinecartTNT": return "minecraft:tnt_minecart";
            case "MushroomCow": return "minecraft:mooshroom";
            case "Ozelot": return "minecraft:ocelot";
            case "PigZombie": return "minecraft:zombie_pigman";
            case "PrimedTnt": return "minecraft:tnt";
            case "SnowMan": return "minecraft:snowman";
            case "ThrownEgg": return "minecraft:egg";
            case "ThrownEnderpearl": return "minecraft:ender_pearl";
            case "ThrownExpBottle": return "minecraft:xp_bottle";
            case "ThrownPotion": return "minecraft:potion";
            case "WitherBoss": return "minecraft:wither";
            case "XPOrb": return "minecraft:xp_orb";
            default: return "minecraft:" + name.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        }
    }
}
