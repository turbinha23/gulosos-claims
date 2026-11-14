package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Menus do cla: principal, membros, configuracoes e estilo da tag. */
public class ClanMenus {

    private static final int[] LIST_SLOTS = new int[28];
    static {
        int i = 0;
        for (int r = 1; r <= 4; r++) for (int c = 1; c <= 7; c++) LIST_SLOTS[i++] = r * 9 + c;
    }

    private static final Material[] DYES = {
            Material.RED_DYE, Material.ORANGE_DYE, Material.YELLOW_DYE, Material.LIME_DYE, Material.GREEN_DYE,
            Material.LIGHT_BLUE_DYE, Material.BLUE_DYE, Material.PURPLE_DYE, Material.MAGENTA_DYE,
            Material.WHITE_DYE, Material.LIGHT_GRAY_DYE
    };
    private static final int[] COLOR_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22};
    private static final int[] ANIM_SLOTS = {28, 29, 30, 31, 32, 33, 34};

    private final GulososClaims plugin;

    public ClanMenus(GulososClaims plugin) { this.plugin = plugin; }

    private ClanManager cm() { return plugin.clans(); }

    private static Component title(String sub) {
        return Msg.glyph(Msg.LOGO_CHAT).append(Component.text("  " + sub, NamedTextColor.DARK_GRAY));
    }

    private void err(Player p, String mm) {
        Msg.send(p, mm);
        Fx.errorSound(p);
    }

    // =============== PRINCIPAL ===============

    public void main(Player p) {
        Clan c = cm().of(p.getUniqueId());
        if (c == null) noClan(p); else clanMain(p, c);
    }

    private void noClan(Player p) {
        Menu m = new Menu(title("Clãs"), 3);
        m.set(11, Items.of(Material.BOOK, "<yellow><bold>Como criar um clã",
                "<gray>Escreve no chat:", "<white>/clan criar [nome] [tag]", "",
                "<dark_gray>Exemplo: /clan criar Gulosos GLS"), null);
        ClanManager.Invite inv = cm().inviteOf(p.getUniqueId());
        if (inv != null) {
            m.set(13, Items.of(Material.LIME_CONCRETE, "<green><bold>Aceitar convite",
                    "<gray>Clã: <white>" + Items.esc(inv.clanName()),
                    "<gray>Convidado por: <white>" + Items.esc(inv.inviter()), "", "<yellow>Clica para entrar"), e -> {
                p.closeInventory();
                String er = cm().accept(p);
                if (er != null) err(p, er); else Fx.successSound(p);
            });
        }
        m.set(15, Items.of(Material.PAPER, "<aqua><bold>Lista de clãs", "<gray>Vê os clãs do servidor.", "", "<yellow>Clica para ver"), e -> {
            p.closeInventory();
            p.performCommand("clan lista");
        });
        m.set(22, Items.of(Material.BARRIER, "<red>Fechar"), e -> p.closeInventory());
        m.animateBorder(plugin).open(p);
    }

    private ItemStack infoItem(Clan c, Clan.Role role, int t) {
        ItemStack it = Items.of(Material.SHIELD, "<white>x",
                "<gray>O teu cargo: <gold>" + role.nome,
                "<gray>Membros: <white>" + c.members.size() + "/" + cm().maxMembers(),
                "<gray>Tag: <white>" + Items.esc(ClanStyle.describe(c.style)),
                c.description.isEmpty() ? "<dark_gray>Sem descrição" : "<gray>" + Items.esc(c.description));
        ItemMeta meta = it.getItemMeta();
        meta.displayName(cm().tagOf(c, t, false).append(Component.text(" " + c.name, NamedTextColor.WHITE))
                .decoration(TextDecoration.ITALIC, false));
        it.setItemMeta(meta);
        return it;
    }

    private void clanMain(Player p, Clan c) {
        UUID me = p.getUniqueId();
        Clan.Role role = cm().roleOf(c, me);
        boolean vice = role.nivel() >= Clan.Role.VICE.nivel();
        boolean oficial = role.nivel() >= Clan.Role.OFICIAL.nivel();
        Menu m = new Menu(title("Clã " + (c.name.length() > 14 ? c.name.substring(0, 14) : c.name)), 6);

        m.set(4, infoItem(c, role, 0), null);

        m.set(10, Items.of(Material.PLAYER_HEAD, "<aqua><bold>Membros",
                "<gray>Total: <white>" + c.members.size() + "/" + cm().maxMembers(),
                "<gray>Gere cargos e expulsões.", "", "<yellow>Clica para abrir"), e -> members(p, c));

        if (oficial) {
            m.set(12, Items.of(Material.EMERALD, "<green><bold>Convidar jogador",
                    "<gray>Convida alguém que esteja online.", "", "<yellow>Clica e escreve o nome no chat"), e ->
                    plugin.prompt(p, "<gray>Escreve o <yellow>nome do jogador<gray> a convidar <dark_gray>('cancelar' para sair)", text -> {
                        Player t = Bukkit.getPlayerExact(text.trim());
                        if (t == null) err(p, "<red>Esse jogador não está online.");
                        else {
                            String er = cm().inviteAndNotify(p, t);
                            if (er != null) err(p, er);
                        }
                        main(p);
                    }));
        }

        List<String> homeLore = new ArrayList<>(List.of("<gray>Clique esquerdo: <white>teleportar"));
        if (vice) homeLore.add("<gray>Clique direito: <white>definir aqui");
        m.set(14, Items.of(Material.RED_BED, "<light_purple><bold>Home do clã", homeLore.toArray(new String[0])), e -> {
            p.closeInventory();
            if (e.isRightClick() && vice) {
                String er = cm().setHome(p, c);
                if (er != null) err(p, er);
                else cm().broadcast(c, "<green>A home do clã foi definida por <white><n></white>.", Msg.p("n", p.getName()));
            } else {
                Location h = cm().homeOf(c);
                if (h == null) err(p, "<red>O clã ainda não tem home.");
                else Fx.teleportCountdown(plugin, p, h, "Home do clã");
            }
        });

        boolean chatOn = cm().inChatMode(me);
        m.set(16, Items.of(Material.WRITABLE_BOOK, "<green><bold>Chat do clã",
                chatOn ? "<green>● Ativado" : "<red>● Desativado",
                "<gray>Quando ativo, só o clã vê o que escreves.", "<gray>Também podes usar <white>/cc [msg]", "",
                "<yellow>Clica para alterar"), e -> {
            cm().toggleChat(me);
            clanMain(p, c);
        });

        if (vice) {
            m.set(28, Items.of(Material.COMPARATOR, "<gold><bold>Configurações",
                    "<gray>Fogo amigo, descrição e tag.", "", "<yellow>Clica para abrir"), e -> settings(p, c));
            m.set(30, Items.of(Material.NAME_TAG, "<light_purple><bold>Estilo da tag",
                    "<gray>Cor ou animação da tag", "<gray>na lista TAB e no chat.", "", "<yellow>Clica para abrir"), e -> style(p));
        }

        m.set(32, Items.of(Material.PAPER, "<yellow><bold>Informação no chat",
                "<gray>Mostra os dados do clã.", "", "<yellow>Clica para ver"), e -> {
            p.closeInventory();
            p.performCommand("clan info");
        });

        boolean leader = role == Clan.Role.LIDER;
        m.set(34, Items.of(leader ? Material.TNT_MINECART : Material.RED_DYE,
                leader ? "<red><bold>Dissolver clã" : "<red><bold>Sair do clã",
                leader ? "<gray>Apaga o clã para sempre." : "<gray>Deixas de pertencer ao clã.",
                "", "<yellow>Clica para continuar"), e -> confirm(p, c, leader));

        m.set(49, Items.of(Material.BARRIER, "<red>Fechar"), e -> p.closeInventory());
        m.animateBorder(plugin);
        m.addTicker(plugin, 3, t -> m.getInventory().setItem(4, infoItem(c, role, t)));
        m.open(p);
        p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_ENDER_CHEST_OPEN, 0.6f, 1.3f);
    }

    // =============== MEMBROS ===============

    public void members(Player p, Clan c) {
        Clan.Role mine = cm().roleOf(c, p.getUniqueId());
        List<Map.Entry<UUID, Clan.Role>> list = new ArrayList<>(c.members.entrySet());
        list.sort((a, b) -> b.getValue().nivel() - a.getValue().nivel());

        Menu m = new Menu(title("Membros"), 6);
        for (int i = 0; i < list.size() && i < 28; i++) {
            final UUID id = list.get(i).getKey();
            final Clan.Role r = list.get(i).getValue();
            boolean online = Bukkit.getPlayer(id) != null;
            boolean canAct = mine.nivel() >= Clan.Role.OFICIAL.nivel() && r.nivel() < mine.nivel() && !id.equals(p.getUniqueId());

            List<Component> lore = new ArrayList<>();
            lore.add(Msg.mm("<gray>Cargo: <gold>" + r.nome).decoration(TextDecoration.ITALIC, false));
            lore.add(Msg.mm(online ? "<green>● Online" : "<dark_gray>● Offline").decoration(TextDecoration.ITALIC, false));
            if (canAct) {
                lore.add(Component.empty());
                if (mine.nivel() >= Clan.Role.VICE.nivel()) {
                    lore.add(Msg.mm("<green>Clique esquerdo: promover").decoration(TextDecoration.ITALIC, false));
                    lore.add(Msg.mm("<yellow>Clique direito: despromover").decoration(TextDecoration.ITALIC, false));
                }
                lore.add(Msg.mm("<red>Shift + esquerdo: expulsar").decoration(TextDecoration.ITALIC, false));
            }
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
            meta.displayName(Msg.mm("<white><bold>" + Items.esc(c.nameOf(id))).decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            head.setItemMeta(meta);

            m.set(LIST_SLOTS[i], head, canAct ? e -> {
                ClickType ct = e.getClick();
                String er;
                if (ct == ClickType.SHIFT_LEFT) er = cm().kick(p, c, id);
                else if (ct == ClickType.LEFT) er = cm().promote(p, c, id);
                else if (ct == ClickType.RIGHT) er = cm().demote(p, c, id);
                else return;
                if (er != null) err(p, er);
                members(p, c);
            } : null);
        }
        m.set(49, Items.of(Material.DARK_OAK_DOOR, "<yellow>Voltar"), e -> main(p));
        m.animateBorder(plugin).open(p);
    }

    // =============== CONFIGURACOES ===============

    public void settings(Player p, Clan c) {
        boolean leader = cm().roleOf(c, p.getUniqueId()) == Clan.Role.LIDER;
        Menu m = new Menu(title("Configurações"), 4);

        ItemStack ff = Items.of(Material.IRON_SWORD, (c.friendlyFire ? "<red><bold>" : "<green><bold>") + "Fogo amigo",
                "<gray>Os membros podem lutar entre si.", "",
                c.friendlyFire ? "<red>● Ativado" : "<green>● Desativado", "<yellow>Clica para alterar");
        m.set(11, c.friendlyFire ? Items.glow(ff) : ff, e -> {
            String er = cm().toggleFriendlyFire(p, c);
            if (er != null) err(p, er);
            settings(p, c);
        });

        m.set(13, Items.of(Material.BOOK, "<yellow><bold>Descrição",
                c.description.isEmpty() ? "<dark_gray>Sem descrição" : "<gray>" + Items.esc(c.description),
                "", "<yellow>Clica e escreve no chat"), e ->
                plugin.prompt(p, "<gray>Escreve a <yellow>descrição<gray> do clã <dark_gray>(máx. 60 letras, 'cancelar' para sair)", text -> {
                    String er = cm().setDescription(p, c, text.trim());
                    if (er != null) err(p, er); else Msg.send(p, "<green>Descrição atualizada.");
                    settings(p, c);
                }));

        m.set(15, Items.of(Material.OAK_SIGN, "<gold><bold>Tag do clã",
                "<gray>Atual: <white>" + Items.esc(c.tag), "",
                leader ? "<yellow>Clica e escreve a nova tag" : "<dark_gray>Só o líder pode mudar"), leader ? e ->
                plugin.prompt(p, "<gray>Escreve a <yellow>nova tag<gray> <dark_gray>(2 a 5 letras/números, 'cancelar' para sair)", text -> {
                    String er = cm().changeTag(p, c, text.trim());
                    if (er != null) err(p, er); else Msg.send(p, "<green>Tag alterada.");
                    settings(p, c);
                }) : null);

        m.set(31, Items.of(Material.DARK_OAK_DOOR, "<yellow>Voltar"), e -> main(p));
        m.animateBorder(plugin).open(p);
    }

    // =============== ESTILO DA TAG ===============

    private ItemStack styleItem(Material mat, Clan c, String style, int t, boolean selected) {
        ItemStack it = Items.of(mat, "<white>x",
                "<gray>Estilo: <white>" + Items.esc(ClanStyle.describe(style)), "",
                selected ? "<green>● Selecionado" : "<yellow>Clica para usar");
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text("[", NamedTextColor.DARK_GRAY)
                .append(ClanStyle.render(style, c.tag, t))
                .append(Component.text("]", NamedTextColor.DARK_GRAY))
                .decoration(TextDecoration.ITALIC, false));
        if (selected) meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return it;
    }

    private void apply(Player p, Clan c, String style) {
        String er = cm().setStyle(p, c, style);
        if (er != null) { err(p, er); return; }
        p.sendMessage(Msg.prefix().append(Msg.mm("<green>Tag do clã: ")).append(cm().tagOf(c, 0, true)));
        Fx.successSound(p);
        style(p);
    }

    public void style(Player p) {
        Clan c = cm().of(p.getUniqueId());
        if (c == null) { err(p, "<red>Não pertences a nenhum clã."); return; }
        if (cm().roleOf(c, p.getUniqueId()).nivel() < Clan.Role.VICE.nivel()) {
            err(p, "<red>Só o <gold>líder</gold> e os <gold>vice-líderes</gold> podem mudar o estilo da tag.");
            return;
        }
        Menu m = new Menu(title("Estilo da tag"), 5);
        m.set(4, styleItem(Material.NAME_TAG, c, c.style, 0, false), null);

        int idx = 0;
        for (Map.Entry<String, Integer> en : ClanStyle.COLORS.entrySet()) {
            final String st = "solid:" + ClanStyle.hex(en.getValue());
            m.set(COLOR_SLOTS[idx], styleItem(DYES[idx], c, st, 0, st.equals(c.style)), e -> apply(p, c, st));
            idx++;
        }
        for (int i = 0; i < ClanStyle.ANIMATED.size() && i < ANIM_SLOTS.length; i++) {
            final String st = ClanStyle.ANIMATED.get(i);
            NameStyle.Style ns = NameStyle.find(st);
            Material mat = ns == null ? Material.NAME_TAG : ns.material();
            m.set(ANIM_SLOTS[i], styleItem(mat, c, st, 0, st.equals(c.style)), e -> apply(p, c, st));
        }
        m.set(24, Items.of(Material.PAPER, "<yellow><bold>Cor personalizada",
                "<gray>Usa no chat:", "<white>/clanestilo #FF8800",
                "<gray>ou um gradiente com 2 cores:", "<white>/clanestilo #FF0000 #0000FF"), null);
        m.set(40, Items.of(Material.DARK_OAK_DOOR, "<yellow>Voltar"), e -> main(p));
        m.animateBorder(plugin);
        m.addTicker(plugin, 3, t -> {
            m.getInventory().setItem(4, styleItem(Material.NAME_TAG, c, c.style, t, false));
            for (int i = 0; i < ClanStyle.ANIMATED.size() && i < ANIM_SLOTS.length; i++) {
                String st = ClanStyle.ANIMATED.get(i);
                NameStyle.Style ns = NameStyle.find(st);
                Material mat = ns == null ? Material.NAME_TAG : ns.material();
                m.getInventory().setItem(ANIM_SLOTS[i], styleItem(mat, c, st, t, st.equals(c.style)));
            }
        });
        m.open(p);
    }

    // =============== CONFIRMAR SAIR / DISSOLVER ===============

    private void confirm(Player p, Clan c, boolean disband) {
        Menu m = new Menu(title(disband ? "Dissolver clã?" : "Sair do clã?"), 3);
        m.set(11, Items.of(Material.LIME_CONCRETE, "<green><bold>Sim",
                disband ? "<gray>O clã <white>" + Items.esc(c.name) + "<gray> será apagado." : "<gray>Vais sair de <white>" + Items.esc(c.name)), e -> {
            p.closeInventory();
            String er = disband ? cm().disband(p) : cm().leave(p);
            if (er != null) err(p, er);
        });
        m.set(15, Items.of(Material.RED_CONCRETE, "<red><bold>Não, cancelar"), e -> main(p));
        m.open(p);
    }
}
