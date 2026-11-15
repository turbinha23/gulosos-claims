package pt.gulosos.claims;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** /duels */
public class DuelCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("aceitar", "recusar", "desistir", "stats", "top", "ajuda");

    private final GulososClaims plugin;

    public DuelCommand(GulososClaims plugin) { this.plugin = plugin; }

    private DuelManager dm() { return plugin.duels(); }

    private void fail(Player p, String mm) {
        Msg.send(p, mm);
        Fx.errorSound(p);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            Msg.send(sender, "<red>Este comando só pode ser usado por jogadores.");
            return true;
        }
        UUID me = p.getUniqueId();
        DuelManager.Duel inDuel = dm().of(me);

        if (args.length == 0) {
            if (inDuel != null) { Msg.send(p, "<gray>Estás num duelo. Usa <white>/duels desistir<gray> para sair."); return true; }
            plugin.duelMenus().players(p);
            return true;
        }

        String sub = args[0].toLowerCase();
        // durante o duelo so se pode desistir / ver estatisticas
        if (inDuel != null && !List.of("desistir", "forfeit", "stats", "top", "resposta").contains(sub)) {
            Msg.send(p, "<gray>Estás num duelo. Usa <white>/duels desistir<gray> para sair.");
            return true;
        }

        switch (sub) {
            case "aceitar", "accept" -> {
                String err = dm().accept(p);
                if (err != null) fail(p, err);
            }
            case "recusar", "decline" -> dm().decline(p);
            case "desistir", "forfeit" -> {
                if (inDuel == null || inDuel.state == DuelManager.State.ENDED) {
                    Msg.send(p, "<gray>Não estás em nenhum duelo.");
                } else {
                    dm().finish(inDuel, inDuel.other(me), me, "desistência");
                }
            }
            case "stats" -> stats(p, args.length >= 2 ? args[1] : null);
            case "top" -> top(p);
            case "ajuda", "help" -> help(p);
            case "resposta" -> {
                if (args.length >= 2 && !plugin.answerPrompt(p, args[1]))
                    Msg.send(p, "<gray>Não há nenhuma pergunta à espera de resposta.");
            }
            case "admin" -> admin(p, args);
            default -> {
                Player t = Bukkit.getPlayerExact(args[0]);
                if (t == null) fail(p, "<red>Jogador não encontrado (tem de estar online).");
                else if (t.equals(p)) fail(p, "<red>Não te podes desafiar a ti.");
                else if (dm().inDuel(t.getUniqueId())) fail(p, "<red>Esse jogador já está num duelo.");
                else plugin.duelMenus().presets(p, t);
            }
        }
        return true;
    }

    private void help(Player p) {
        Msg.send(p, "<gold><bold>Duelos 1v1");
        String[][] lines = {
                {"/duels", "escolhe um jogador e um preset"},
                {"/duels [jogador]", "desafia logo esse jogador"},
                {"/duels aceitar | recusar", "responde a um desafio"},
                {"/duels desistir", "desiste do duelo (perdes)"},
                {"/duels stats [jogador]", "estatísticas"},
                {"/duels top", "ranking de vitórias"},
        };
        for (String[] l : lines) Msg.send(p, "<yellow><cmd></yellow> <dark_gray>- <gray><desc>", Msg.p("cmd", l[0]), Msg.p("desc", l[1]));
    }

    private void stats(Player p, String nome) {
        UUID id;
        String name;
        if (nome == null) {
            id = p.getUniqueId();
            name = p.getName();
        } else {
            Player on = Bukkit.getPlayerExact(nome);
            OfflinePlayer op = on != null ? on : Bukkit.getOfflinePlayerIfCached(nome);
            if (op == null) { fail(p, "<red>Jogador não encontrado."); return; }
            id = op.getUniqueId();
            name = op.getName() == null ? nome : op.getName();
        }
        DuelManager.Stat s = dm().statOf(id);
        int w = s == null ? 0 : s.wins, l = s == null ? 0 : s.losses;
        int streak = s == null ? 0 : s.streak, best = s == null ? 0 : s.best;
        Msg.send(p, "<gold><bold>Duelos de <n>", Msg.p("n", name));
        Msg.send(p, "<gray>Vitórias: <green><vit> <dark_gray>| <gray>Derrotas: <red><der> <dark_gray>| <gray>Série: <yellow><serie> <dark_gray>| <gray>Melhor série: <gold><melhor>",
                Msg.p("vit", w), Msg.p("der", l), Msg.p("serie", streak), Msg.p("melhor", best));
    }

    private void top(Player p) {
        List<Map.Entry<UUID, DuelManager.Stat>> list = new ArrayList<>(dm().allStats().entrySet());
        list.removeIf(e -> e.getValue().wins == 0);
        list.sort((a, b) -> b.getValue().wins - a.getValue().wins);
        if (list.isEmpty()) { Msg.send(p, "<gray>Ainda ninguém ganhou um duelo."); return; }
        Msg.send(p, "<gold><bold>Ranking de duelos");
        for (int i = 0; i < Math.min(10, list.size()); i++) {
            DuelManager.Stat s = list.get(i).getValue();
            Msg.send(p, "<gold>#<pos></gold> <white><n></white> <dark_gray>- <green><vit></green> <gray>vitórias, <red><der></red> <gray>derrotas",
                    Msg.p("pos", i + 1), Msg.p("n", s.name), Msg.p("vit", s.wins), Msg.p("der", s.losses));
        }
    }

    // ================= admin: arenas =================

    private void admin(Player p, String[] args) {
        if (!p.hasPermission("gulosos.admin")) { fail(p, "<red>Sem permissão."); return; }
        if (args.length < 3 || !args[1].equalsIgnoreCase("arena")) {
            Msg.send(p, "<gray>Uso: <white>/duels admin arena [criar | spawn1 | spawn2 | remover] [nome]");
            Msg.send(p, "<gray>      <white>/duels admin arena lista");
            return;
        }
        String act = args[2].toLowerCase();
        if (act.equals("lista")) {
            if (dm().arenas().isEmpty()) { Msg.send(p, "<gray>Não há arenas. Cria uma com <white>/duels admin arena criar [nome]"); return; }
            for (DuelArena a : dm().arenas()) {
                Msg.send(p, "<yellow><n></yellow> <dark_gray>- <gray>spawn1: <s1> <dark_gray>| <gray>spawn2: <s2> <dark_gray>| <state>",
                        Msg.p("n", a.name), Msg.p("s1", a.s1 == null ? "falta" : "ok"), Msg.p("s2", a.s2 == null ? "falta" : "ok"),
                        Msg.p("state", a.inUse ? "em uso" : (a.ready() ? "pronta" : "incompleta")));
            }
            return;
        }
        if (args.length < 4) { Msg.send(p, "<gray>Falta o nome da arena."); return; }
        String name = args[3];
        String err;
        switch (act) {
            case "criar" -> err = dm().createArena(name);
            case "spawn1" -> err = dm().setSpawn(name, 1, p.getLocation());
            case "spawn2" -> err = dm().setSpawn(name, 2, p.getLocation());
            case "remover" -> err = dm().removeArena(name);
            default -> { Msg.send(p, "<red>Ação desconhecida."); return; }
        }
        if (err != null) { fail(p, err); return; }
        Msg.send(p, "<green>Feito. <gray>Arena <white><n></white>: <white><acao></white>.", Msg.p("n", name), Msg.p("acao", act));
        if (act.equals("criar")) Msg.send(p, "<gray>Agora vai para cada ponto de início e usa <white>/duels admin arena spawn1 " + name + "<gray> e <white>spawn2 " + name + "<gray>.");
    }

    // ================= tab-complete =================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) if (s.startsWith(args[0].toLowerCase())) out.add(s);
            if (sender.hasPermission("gulosos.admin") && "admin".startsWith(args[0].toLowerCase())) out.add("admin");
            for (Player o : Bukkit.getOnlinePlayers())
                if (o.getName().toLowerCase().startsWith(args[0].toLowerCase())) out.add(o.getName());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("stats")) {
            for (Player o : Bukkit.getOnlinePlayers())
                if (o.getName().toLowerCase().startsWith(args[1].toLowerCase())) out.add(o.getName());
        } else if (sender.hasPermission("gulosos.admin") && args[0].equalsIgnoreCase("admin")) {
            if (args.length == 2) out.add("arena");
            else if (args.length == 3) for (String s : List.of("criar", "spawn1", "spawn2", "remover", "lista")) if (s.startsWith(args[2].toLowerCase())) out.add(s);
            else if (args.length == 4) for (DuelArena a : dm().arenas()) if (a.name.toLowerCase().startsWith(args[3].toLowerCase())) out.add(a.name);
        }
        return out;
    }
}
