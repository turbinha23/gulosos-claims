package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.*;

/** /clan, /clanestilo e /cc */
public class ClanCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("menu", "criar", "convidar", "aceitar", "recusar", "sair",
            "expulsar", "promover", "despromover", "lider", "info", "lista", "membros", "sethome", "home",
            "descricao", "ff", "tag", "chat", "dissolver", "ajuda");

    private final GulososClaims plugin;

    public ClanCommand(GulososClaims plugin) { this.plugin = plugin; }

    private ClanManager cm() { return plugin.clans(); }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            Msg.send(sender, "<red>Este comando só pode ser usado por jogadores.");
            return true;
        }
        switch (cmd.getName().toLowerCase()) {
            case "clan" -> clan(p, args);
            case "clanestilo" -> estilo(p, args);
            case "cc" -> clanChat(p, args);
        }
        return true;
    }

    private void fail(Player p, String mm) {
        Msg.send(p, mm);
        Fx.errorSound(p);
    }

    private Clan need(Player p) {
        Clan c = cm().of(p.getUniqueId());
        if (c == null) fail(p, "<red>Não pertences a nenhum clã. Usa <white>/clan criar [nome] [tag]<red>.");
        return c;
    }

    // ================= /clan =================

    private void clan(Player p, String[] args) {
        if (args.length == 0) { plugin.clanMenus().main(p); return; }
        String sub = args[0].toLowerCase();
        UUID me = p.getUniqueId();

        switch (sub) {
            case "menu" -> plugin.clanMenus().main(p);
            case "ajuda", "help" -> help(p);

            case "criar", "create" -> {
                if (args.length < 3) { Msg.send(p, "<gray>Uso: <white>/clan criar [nome] [tag]"); return; }
                String err = cm().create(p, args[1], args[2]);
                if (err != null) fail(p, err);
            }
            case "convidar", "invite" -> {
                if (need(p) == null) return;
                if (args.length < 2) { Msg.send(p, "<gray>Uso: <white>/clan convidar [jogador]"); return; }
                Player t = Bukkit.getPlayerExact(args[1]);
                if (t == null) { fail(p, "<red>Esse jogador não está online."); return; }
                String err = cm().inviteAndNotify(p, t);
                if (err != null) fail(p, err);
            }
            case "aceitar", "accept" -> {
                String err = cm().accept(p);
                if (err != null) fail(p, err); else Fx.successSound(p);
            }
            case "recusar", "decline" -> {
                cm().decline(me);
                Msg.send(p, "<yellow>Convite recusado.");
            }
            case "sair", "leave" -> {
                String err = cm().leave(p);
                if (err != null) fail(p, err); else Msg.send(p, "<yellow>Saíste do clã.");
            }
            case "expulsar", "kick" -> {
                Clan c = need(p);
                if (c == null) return;
                if (args.length < 2) { Msg.send(p, "<gray>Uso: <white>/clan expulsar [jogador]"); return; }
                UUID t = c.findMember(args[1]);
                if (t == null) { fail(p, "<red>Esse jogador não é do teu clã."); return; }
                String err = cm().kick(p, c, t);
                if (err != null) fail(p, err);
            }
            case "promover", "promote" -> {
                Clan c = need(p);
                if (c == null) return;
                if (args.length < 2) { Msg.send(p, "<gray>Uso: <white>/clan promover [jogador]"); return; }
                UUID t = c.findMember(args[1]);
                if (t == null) { fail(p, "<red>Esse jogador não é do teu clã."); return; }
                String err = cm().promote(p, c, t);
                if (err != null) fail(p, err);
            }
            case "despromover", "demote" -> {
                Clan c = need(p);
                if (c == null) return;
                if (args.length < 2) { Msg.send(p, "<gray>Uso: <white>/clan despromover [jogador]"); return; }
                UUID t = c.findMember(args[1]);
                if (t == null) { fail(p, "<red>Esse jogador não é do teu clã."); return; }
                String err = cm().demote(p, c, t);
                if (err != null) fail(p, err);
            }
            case "lider", "leader" -> {
                Clan c = need(p);
                if (c == null) return;
                if (args.length < 2) { Msg.send(p, "<gray>Uso: <white>/clan lider [jogador]"); return; }
                UUID t = c.findMember(args[1]);
                if (t == null) { fail(p, "<red>Esse jogador não é do teu clã."); return; }
                String err = cm().transfer(p, t);
                if (err != null) fail(p, err);
            }
            case "info" -> {
                Clan c = args.length >= 2 ? cm().byName(args[1]) : cm().of(me);
                if (c == null && args.length >= 2) c = cm().byTag(args[1]);
                if (c == null) { fail(p, "<red>Clã não encontrado."); return; }
                info(p, c);
            }
            case "lista", "list", "top" -> list(p);
            case "membros", "members" -> {
                Clan c = need(p);
                if (c != null) members(p, c);
            }
            case "sethome" -> {
                Clan c = need(p);
                if (c == null) return;
                String err = cm().setHome(p, c);
                if (err != null) fail(p, err);
                else cm().broadcast(c, "<green>A home do clã foi definida por <white><n></white>.", Msg.p("n", p.getName()));
            }
            case "home" -> {
                Clan c = need(p);
                if (c == null) return;
                Location h = cm().homeOf(c);
                if (h == null) { fail(p, "<red>O clã ainda não tem home. Um vice-líder pode usar <white>/clan sethome<red>."); return; }
                Fx.teleportCountdown(plugin, p, h, "Home do clã");
            }
            case "descricao", "desc" -> {
                Clan c = need(p);
                if (c == null) return;
                String text = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "";
                String err = cm().setDescription(p, c, text);
                if (err != null) fail(p, err); else Msg.send(p, "<green>Descrição atualizada.");
            }
            case "ff" -> {
                Clan c = need(p);
                if (c == null) return;
                String err = cm().toggleFriendlyFire(p, c);
                if (err != null) fail(p, err);
            }
            case "tag" -> {
                Clan c = need(p);
                if (c == null) return;
                if (args.length < 2) { Msg.send(p, "<gray>Uso: <white>/clan tag [nova tag]"); return; }
                String err = cm().changeTag(p, c, args[1]);
                if (err != null) fail(p, err);
                else p.sendMessage(Msg.prefix().append(Msg.mm("<green>Nova tag: ")).append(cm().tagOf(c, 0, true)));
            }
            case "chat" -> {
                if (need(p) == null) return;
                boolean on = cm().toggleChat(me);
                Msg.send(p, on ? "<green>Chat do clã <bold>ATIVADO</bold>. <gray>As tuas mensagens só o clã vê. Usa <white>/clan chat<gray> para voltar ao normal."
                        : "<yellow>Chat do clã desativado.");
            }
            case "dissolver", "disband" -> {
                Clan c = need(p);
                if (c == null) return;
                if (args.length < 2 || !args[1].equalsIgnoreCase("confirmar")) {
                    Msg.send(p, "<red>Isto apaga o clã para sempre. Para confirmar usa <white>/clan dissolver confirmar<red>.");
                    return;
                }
                String err = cm().disband(p);
                if (err != null) fail(p, err);
            }
            default -> Msg.send(p, "<red>Subcomando desconhecido. <gray>Usa <white>/clan ajuda<gray>.");
        }
    }

    private void help(Player p) {
        Msg.send(p, "<gold><bold>Comandos do clã");
        String[][] lines = {
                {"/clan", "abre o menu do clã"},
                {"/clan criar [nome] [tag]", "cria um clã"},
                {"/clan convidar [jogador]", "convida (Oficial+)"},
                {"/clan aceitar | recusar", "responde a um convite"},
                {"/clan sair", "sai do clã"},
                {"/clan expulsar [jogador]", "expulsa (Oficial+)"},
                {"/clan promover | despromover [jogador]", "gere cargos (Vice+)"},
                {"/clan lider [jogador]", "passa a liderança (Líder)"},
                {"/clan info [clã]", "ver informação"},
                {"/clan membros | lista", "membros / clãs do servidor"},
                {"/clan sethome | home", "home do clã (definir: Vice+)"},
                {"/clan descricao [texto]", "descrição (Vice+)"},
                {"/clan ff", "fogo amigo on/off (Vice+)"},
                {"/clan tag [tag]", "muda a tag (Líder)"},
                {"/clan chat  ou  /cc [msg]", "chat privado do clã"},
                {"/clanestilo", "cor/animação da tag (Vice+)"},
                {"/clan dissolver confirmar", "apaga o clã (Líder)"},
        };
        for (String[] l : lines) Msg.send(p, "<yellow><c1></yellow> <dark_gray>- <gray><c2>", Msg.p("c1", l[0]), Msg.p("c2", l[1]));
    }

    private void info(Player p, Clan c) {
        UUID lead = c.leader();
        int online = 0;
        for (UUID id : c.members.keySet()) if (Bukkit.getPlayer(id) != null) online++;
        Msg.send(p, "<gold><bold>Clã <n>", Msg.p("n", c.name));
        p.sendMessage(Msg.prefix().append(Msg.mm("<gray>Tag: ")).append(cm().tagOf(c, 0, true))
                .append(Msg.mm(" <dark_gray>(<estilo>)", Msg.p("estilo", ClanStyle.describe(c.style)))));
        Msg.send(p, "<gray>Líder: <white><lider> <dark_gray>| <gray>Membros: <white><membros>/<max> <gray>(<green><online></green> online)",
                Msg.p("lider", lead == null ? "?" : c.nameOf(lead)), Msg.p("membros", c.members.size()),
                Msg.p("max", cm().maxMembers()), Msg.p("online", online));
        if (!c.description.isEmpty()) Msg.send(p, "<gray>Descrição: <white><desc>", Msg.p("desc", c.description));
        Msg.send(p, "<gray>Criado em: <white><data> <dark_gray>| <gray>Fogo amigo: <white><ff> <dark_gray>| <gray>Home: <white><home>",
                Msg.p("data", new SimpleDateFormat("dd/MM/yyyy").format(new Date(c.created))),
                Msg.p("ff", c.friendlyFire ? "ligado" : "desligado"), Msg.p("home", c.hasHome() ? "definida" : "não definida"));
    }

    private void members(Player p, Clan c) {
        Msg.send(p, "<gold><bold>Membros de <n> <gray>(<total>/<max>)", Msg.p("n", c.name),
                Msg.p("total", c.members.size()), Msg.p("max", cm().maxMembers()));
        Clan.Role[] roles = Clan.Role.values();
        for (int i = roles.length - 1; i >= 0; i--) {
            Component line = Component.empty();
            boolean any = false;
            for (Map.Entry<UUID, Clan.Role> e : c.members.entrySet()) {
                if (e.getValue() != roles[i]) continue;
                boolean on = Bukkit.getPlayer(e.getKey()) != null;
                line = line.append(Component.text("● ", on ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY))
                        .append(Component.text(c.nameOf(e.getKey()) + "  ", NamedTextColor.WHITE));
                any = true;
            }
            if (any) p.sendMessage(Msg.prefix().append(Component.text(roles[i].nome + ": ", NamedTextColor.GOLD)).append(line));
        }
    }

    private void list(Player p) {
        List<Clan> all = new ArrayList<>(cm().all());
        all.sort((a, b) -> b.members.size() - a.members.size());
        if (all.isEmpty()) { Msg.send(p, "<gray>Ainda não existem clãs. Cria o primeiro com <white>/clan criar"); return; }
        Msg.send(p, "<gold><bold>Clãs do servidor");
        for (int i = 0; i < Math.min(10, all.size()); i++) {
            Clan c = all.get(i);
            p.sendMessage(Msg.prefix().append(Component.text("#" + (i + 1) + " ", NamedTextColor.GOLD))
                    .append(cm().tagOf(c, 0, true))
                    .append(Component.text(" " + c.name, NamedTextColor.WHITE))
                    .append(Component.text("  " + c.members.size() + " membros", NamedTextColor.GRAY)));
        }
    }

    // ================= /clanestilo =================

    private void estilo(Player p, String[] args) {
        Clan c = need(p);
        if (c == null) return;
        if (cm().roleOf(c, p.getUniqueId()).nivel() < Clan.Role.VICE.nivel()) {
            fail(p, "<red>Só o <gold>líder</gold> e os <gold>vice-líderes</gold> podem mudar o estilo da tag.");
            return;
        }
        if (args.length == 0) { plugin.clanMenus().style(p); return; }
        String st = ClanStyle.parse(args);
        if (st == null) {
            Msg.send(p, "<gray>Uso: <white>/clanestilo [cor | #hex | #hex #hex | animado]");
            Msg.send(p, "<gray>Cores: <white><c1>", Msg.p("c1", String.join(", ", ClanStyle.COLORS.keySet())));
            Msg.send(p, "<gray>Animados: <white><c1>", Msg.p("c1", String.join(", ", ClanStyle.ANIMATED)));
            return;
        }
        String err = cm().setStyle(p, c, st);
        if (err != null) { fail(p, err); return; }
        p.sendMessage(Msg.prefix().append(Msg.mm("<green>Tag do clã: ")).append(cm().tagOf(c, 0, true)));
        Fx.successSound(p);
    }

    // ================= /cc =================

    public static Component clanLine(ClanManager cm, Player src, Clan c, Component message) {
        Clan.Role r = cm.roleOf(c, src.getUniqueId());
        return Component.text("[Clã] ", NamedTextColor.GREEN)
                .append(Component.text(r.nome + " ", NamedTextColor.GRAY))
                .append(Component.text(src.getName(), NamedTextColor.WHITE))
                .append(Component.text(": ", NamedTextColor.GRAY))
                .append(message.colorIfAbsent(NamedTextColor.GREEN));
    }

    private void clanChat(Player p, String[] args) {
        Clan c = need(p);
        if (c == null) return;
        if (args.length == 0) {
            boolean on = cm().toggleChat(p.getUniqueId());
            Msg.send(p, on ? "<green>Chat do clã <bold>ATIVADO</bold>." : "<yellow>Chat do clã desativado.");
            return;
        }
        Component line = clanLine(cm(), p, c, Component.text(String.join(" ", args)));
        for (UUID id : c.members.keySet()) {
            Player t = Bukkit.getPlayer(id);
            if (t != null) t.sendMessage(line);
        }
    }

    // ================= tab-complete =================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String n = cmd.getName().toLowerCase();
        if (n.equals("clan")) {
            if (args.length == 1) {
                for (String s : SUBS) if (s.startsWith(args[0].toLowerCase())) out.add(s);
            } else if (args.length == 2 && sender instanceof Player p) {
                String sub = args[0].toLowerCase();
                if (sub.equals("convidar")) {
                    for (Player o : Bukkit.getOnlinePlayers())
                        if (o.getName().toLowerCase().startsWith(args[1].toLowerCase())) out.add(o.getName());
                } else if (List.of("expulsar", "promover", "despromover", "lider").contains(sub)) {
                    Clan c = cm().of(p.getUniqueId());
                    if (c != null) for (UUID id : c.members.keySet())
                        if (c.nameOf(id).toLowerCase().startsWith(args[1].toLowerCase())) out.add(c.nameOf(id));
                } else if (sub.equals("info")) {
                    for (Clan c : cm().all()) if (c.name.toLowerCase().startsWith(args[1].toLowerCase())) out.add(c.name);
                } else if (sub.equals("dissolver") && "confirmar".startsWith(args[1].toLowerCase())) {
                    out.add("confirmar");
                }
            }
        } else if (n.equals("clanestilo") && args.length == 1) {
            for (String s : ClanStyle.COLORS.keySet()) if (s.startsWith(args[0].toLowerCase())) out.add(s);
            for (String s : ClanStyle.ANIMATED) if (s.startsWith(args[0].toLowerCase())) out.add(s);
        }
        return out;
    }
}
