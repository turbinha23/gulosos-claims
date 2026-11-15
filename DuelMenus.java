package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Menus dos duelos: escolher jogador e escolher o preset; depois pergunta no chat se e apostado. */
public class DuelMenus {

    private static final int[] LIST_SLOTS = new int[28];
    static {
        int i = 0;
        for (int r = 1; r <= 4; r++) for (int c = 1; c <= 7; c++) LIST_SLOTS[i++] = r * 9 + c;
    }
    private static final int[] PRESET_SLOTS = {10, 11, 12, 13, 14, 15, 16};

    private final GulososClaims plugin;

    public DuelMenus(GulososClaims plugin) { this.plugin = plugin; }

    private static Component title(String sub) {
        return Msg.glyph(Msg.LOGO_CHAT).append(Component.text("  " + sub, NamedTextColor.DARK_GRAY));
    }

    private void err(Player p, String mm) {
        Msg.send(p, mm);
        Fx.errorSound(p);
    }

    // =============== ESCOLHER O ADVERSARIO ===============

    public void players(Player p) {
        List<Player> list = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!o.equals(p) && !plugin.duels().inDuel(o.getUniqueId())) list.add(o);
        }
        Menu m = new Menu(title("Duelos"), 6);
        if (list.isEmpty()) {
            m.set(22, Items.of(Material.PAPER, "<gray>Não há ninguém disponível", "<yellow>Convida um amigo para jogar!"), null);
        }
        for (int i = 0; i < list.size() && i < 28; i++) {
            final UUID tid = list.get(i).getUniqueId();
            Player t = list.get(i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(t);
            meta.displayName(Msg.mm("<white><bold>" + Items.esc(t.getName())).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Msg.mm("<yellow>Clica para desafiar").decoration(TextDecoration.ITALIC, false)));
            head.setItemMeta(meta);
            m.set(LIST_SLOTS[i], head, e -> {
                Player target = Bukkit.getPlayer(tid);
                if (target == null) { err(p, "<red>Esse jogador já não está online."); players(p); return; }
                presets(p, target);
            });
        }
        m.set(45, Items.of(Material.BOOK, "<gold><bold>As tuas estatísticas", "<gray>Vitórias, derrotas e série.", "", "<yellow>Clica para ver"), e -> {
            p.closeInventory();
            p.performCommand("duels stats");
        });
        m.set(53, Items.of(Material.GOLDEN_HELMET, "<gold><bold>Ranking", "<gray>Os melhores duelistas.", "", "<yellow>Clica para ver"), e -> {
            p.closeInventory();
            p.performCommand("duels top");
        });
        m.set(49, Items.of(Material.BARRIER, "<red>Fechar"), e -> p.closeInventory());
        m.animateBorder(plugin).open(p);
    }

    // =============== ESCOLHER O PRESET ===============

    public void presets(Player p, Player target) {
        final UUID tid = target.getUniqueId();
        Menu m = new Menu(title("Duelo vs " + (target.getName().length() > 12 ? target.getName().substring(0, 12) : target.getName())), 4);
        for (int i = 0; i < DuelPreset.ALL.size() && i < PRESET_SLOTS.length; i++) {
            DuelPreset preset = DuelPreset.ALL.get(i);
            String[] lore = new String[preset.descricao().size() + 2];
            for (int k = 0; k < preset.descricao().size(); k++) lore[k] = "<gray>" + preset.descricao().get(k);
            lore[lore.length - 2] = "";
            lore[lore.length - 1] = "<yellow>Clica para escolher";
            m.set(PRESET_SLOTS[i], Items.of(preset.icon(), "<gold><bold>" + preset.nome(), lore), e -> askBet(p, tid, preset));
        }
        m.set(31, Items.of(Material.DARK_OAK_DOOR, "<yellow>Voltar"), e -> players(p));
        m.animateBorder(plugin).open(p);
    }

    // =============== PERGUNTA NO CHAT: APOSTADO? ===============

    private Component button(String text, NamedTextColor color, String command) {
        return Component.text(text, color, TextDecoration.BOLD).clickEvent(ClickEvent.runCommand(command));
    }

    private void askBet(Player p, UUID tid, DuelPreset preset) {
        plugin.prompt(p, "<gray>Esta luta é <gold>apostada<gray>? Escreve <green>sim<gray> ou <red>não<gray> no chat <dark_gray>('cancelar' para sair)", text -> {
            String a = text.trim().toLowerCase();
            if (a.startsWith("s") || a.equals("y") || a.equals("yes")) askAmount(p, tid, preset);
            else if (a.startsWith("n")) send(p, tid, preset, 0);
            else {
                Msg.send(p, "<red>Responde com <white>sim<red> ou <white>não<red>.");
                askBet(p, tid, preset);
            }
        });
        p.sendMessage(Msg.prefix().append(button("[SIM]", NamedTextColor.GREEN, "/duels resposta sim"))
                .append(Component.text("  "))
                .append(button("[NÃO]", NamedTextColor.RED, "/duels resposta nao")));
    }

    private void askAmount(Player p, UUID tid, DuelPreset preset) {
        int rem = plugin.claims().remainingBlocks(p.getUniqueId());
        int max = Math.min(rem, plugin.getConfig().getInt("duelos.aposta-max-blocos", 5000));
        if (max < 1) {
            err(p, "<red>Não tens blocos de terreno livres para apostar. <gray>O duelo será enviado sem aposta.");
            send(p, tid, preset, 0);
            return;
        }
        plugin.prompt(p, "<gray>Quantos <gold>blocos de terreno<gray> queres apostar? <dark_gray>(1 a " + max + ", 'cancelar' para sair)", text -> {
            int bet;
            try {
                bet = Integer.parseInt(text.trim());
            } catch (NumberFormatException ex) {
                bet = -1;
            }
            if (bet < 1 || bet > max) {
                err(p, "<red>Escreve um número entre 1 e " + max + ".");
                askAmount(p, tid, preset);
                return;
            }
            send(p, tid, preset, bet);
        });
    }

    private void send(Player p, UUID tid, DuelPreset preset, int bet) {
        Player target = Bukkit.getPlayer(tid);
        if (target == null) { err(p, "<red>Esse jogador já não está online."); return; }
        String er = plugin.duels().challenge(p, target, preset, bet);
        if (er != null) err(p, er);
    }
}
