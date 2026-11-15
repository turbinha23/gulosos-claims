package pt.gulosos.claims;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.util.List;
import java.util.Set;

/** Um "kit" de duelo: o que cada jogador recebe quando a luta comeca. */
public record DuelPreset(String id, String nome, Material icon, List<String> descricao, Set<Material> colocaveis) {

    public static final List<DuelPreset> ALL = List.of(
            new DuelPreset("sword", "Sword PvP", Material.DIAMOND_SWORD,
                    List.of("Armadura de diamante (Prot IV)", "Espada Sharp V + Fire Aspect", "Escudo, maçãs douradas e pérolas"), Set.of()),
            new DuelPreset("axe", "Axe PvP", Material.DIAMOND_AXE,
                    List.of("Armadura de diamante (Prot IV)", "Machado Sharp V (parte escudos)", "Escudo, maçãs douradas e pérolas"), Set.of()),
            new DuelPreset("crystal", "Crystal PvP", Material.END_CRYSTAL,
                    List.of("Armadura de netherite (Prot IV)", "Espada Sharp V, obsidiana e cristais", "Totens, maçãs encantadas e pérolas",
                            "As construções são removidas no fim"), Set.of(Material.OBSIDIAN)),
            new DuelPreset("diamond", "Diamond SMP", Material.DIAMOND_CHESTPLATE,
                    List.of("Armadura de diamante (Prot II)", "Espada Sharp III e arco Power III", "Escudo, comida e maçãs douradas"), Set.of()),
            new DuelPreset("netherite", "Netherite SMP", Material.NETHERITE_CHESTPLATE,
                    List.of("Armadura de netherite (Prot III)", "Espada de netherite Sharp IV", "Escudo, pérolas e maçãs douradas"), Set.of()),
            new DuelPreset("bow", "Bow PvP", Material.BOW,
                    List.of("Armadura de ferro (Prot II)", "Arco Power V + Punch II + Flame", "Setas, espada de pedra e comida"), Set.of()),
            new DuelPreset("pot", "Pot PvP", Material.SPLASH_POTION,
                    List.of("Armadura de diamante (Prot IV)", "Espada Sharp IV", "Poções de cura, velocidade e força"), Set.of())
    );

    public static DuelPreset find(String id) {
        for (DuelPreset p : ALL) if (p.id().equals(id)) return p;
        return null;
    }

    // ---------- construcao dos itens ----------

    private static ItemStack e(Material m, Object... ench) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        for (int k = 0; k + 1 < ench.length; k += 2) {
            meta.addEnchant((Enchantment) ench[k], (Integer) ench[k + 1], true);
        }
        it.setItemMeta(meta);
        return it;
    }

    private static void armor(Player p, Material helmet, Material chest, Material legs, Material boots, int prot, int unb) {
        PlayerInventory inv = p.getInventory();
        inv.setHelmet(e(helmet, Enchantment.PROTECTION, prot, Enchantment.UNBREAKING, unb));
        inv.setChestplate(e(chest, Enchantment.PROTECTION, prot, Enchantment.UNBREAKING, unb));
        inv.setLeggings(e(legs, Enchantment.PROTECTION, prot, Enchantment.UNBREAKING, unb));
        inv.setBoots(e(boots, Enchantment.PROTECTION, prot, Enchantment.UNBREAKING, unb, Enchantment.FEATHER_FALLING, 4));
    }

    private static ItemStack potion(Material mat, PotionType type) {
        ItemStack it = new ItemStack(mat);
        PotionMeta pm = (PotionMeta) it.getItemMeta();
        pm.setBasePotionType(type);
        it.setItemMeta(pm);
        return it;
    }

    /** Limpa o inventario do jogador e da-lhe este kit. */
    public void give(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        switch (id) {
            case "sword" -> {
                armor(p, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 4, 3);
                inv.setItem(0, e(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3, Enchantment.FIRE_ASPECT, 2));
                inv.setItem(1, new ItemStack(Material.ENDER_PEARL, 8));
                inv.setItem(2, new ItemStack(Material.GOLDEN_APPLE, 16));
                inv.setItem(3, new ItemStack(Material.COOKED_BEEF, 32));
                inv.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case "axe" -> {
                armor(p, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 4, 3);
                inv.setItem(0, e(Material.DIAMOND_AXE, Enchantment.SHARPNESS, 5, Enchantment.EFFICIENCY, 5, Enchantment.UNBREAKING, 3));
                inv.setItem(1, new ItemStack(Material.ENDER_PEARL, 8));
                inv.setItem(2, new ItemStack(Material.GOLDEN_APPLE, 16));
                inv.setItem(3, new ItemStack(Material.COOKED_BEEF, 32));
                inv.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case "crystal" -> {
                armor(p, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS, 4, 3);
                inv.setItem(0, e(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 5, Enchantment.UNBREAKING, 3));
                inv.setItem(1, new ItemStack(Material.OBSIDIAN, 64));
                inv.setItem(2, new ItemStack(Material.END_CRYSTAL, 64));
                inv.setItem(3, new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 16));
                inv.setItem(4, new ItemStack(Material.ENDER_PEARL, 16));
                inv.setItem(5, new ItemStack(Material.TOTEM_OF_UNDYING));
                inv.setItem(6, new ItemStack(Material.TOTEM_OF_UNDYING));
                inv.setItem(7, new ItemStack(Material.TOTEM_OF_UNDYING));
                inv.setItem(8, new ItemStack(Material.OBSIDIAN, 64));
                inv.setItemInOffHand(new ItemStack(Material.TOTEM_OF_UNDYING));
            }
            case "diamond" -> {
                armor(p, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 2, 2);
                inv.setItem(0, e(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 3, Enchantment.UNBREAKING, 2));
                inv.setItem(1, e(Material.BOW, Enchantment.POWER, 3, Enchantment.UNBREAKING, 2));
                inv.setItem(2, new ItemStack(Material.GOLDEN_APPLE, 8));
                inv.setItem(3, new ItemStack(Material.COOKED_BEEF, 16));
                inv.setItem(8, new ItemStack(Material.ARROW, 32));
                inv.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case "netherite" -> {
                armor(p, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS, 3, 3);
                inv.setItem(0, e(Material.NETHERITE_SWORD, Enchantment.SHARPNESS, 4, Enchantment.UNBREAKING, 3));
                inv.setItem(1, new ItemStack(Material.ENDER_PEARL, 8));
                inv.setItem(2, new ItemStack(Material.GOLDEN_APPLE, 16));
                inv.setItem(3, new ItemStack(Material.COOKED_BEEF, 16));
                inv.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case "bow" -> {
                armor(p, Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS, 2, 2);
                inv.setItem(0, e(Material.BOW, Enchantment.POWER, 5, Enchantment.PUNCH, 2, Enchantment.FLAME, 1, Enchantment.UNBREAKING, 3));
                inv.setItem(1, new ItemStack(Material.STONE_SWORD));
                inv.setItem(2, new ItemStack(Material.GOLDEN_APPLE, 8));
                inv.setItem(3, new ItemStack(Material.COOKED_BEEF, 16));
                inv.setItem(8, new ItemStack(Material.ARROW, 64));
                inv.setItem(9, new ItemStack(Material.ARROW, 64));
            }
            case "pot" -> {
                armor(p, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 4, 3);
                inv.setItem(0, e(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 4, Enchantment.UNBREAKING, 3));
                inv.setItem(1, new ItemStack(Material.ENDER_PEARL, 8));
                inv.setItem(2, potion(Material.POTION, PotionType.STRONG_SWIFTNESS));
                inv.setItem(3, potion(Material.POTION, PotionType.STRONG_STRENGTH));
                for (int i = 4; i < 36; i++) inv.setItem(i, potion(Material.SPLASH_POTION, PotionType.STRONG_HEALING));
            }
            default -> { }
        }
    }
}
