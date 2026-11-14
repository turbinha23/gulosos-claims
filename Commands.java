package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Commands implements CommandExecutor, TabCompleter {

    private final GulososClaims plugin;
    private final Map<UUID, Long> globalCooldown = new HashMap<>();

    public Commands(GulososClaims plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase();

        if (name.equals("blocos") && args.length >= 1 && args[0].equalsIgnoreCase("dar")) {
            return giveBlocks(sender, args);
        }

        if (!(sender instanceof Player p)) {
            Msg.send(sender, "<red>Este comando só pode ser usado por jogadores.");
            return true;
        }

        switch (name) {
            case "claim" -> {
                if (args.length == 0) plugin.giveTool(p);
                else if (args[0].equalsIgnoreCase("confirmar")) plugin.shovel().confirm(p);
                else if (args[0].equalsIgnoreCase("cancelar")) plugin.shovel().cancel(p);
                else Msg.send(p, "<gray>Uso: <white>/claim <gray>| <white>/claim confirmar <gray>| <white>/claim cancelar");
            }
            case "blocos" -> plugin.showBlocks(p);
            case "terrenos" -> plugin.menus().main(p);
            case "g" -> {
                if (args.length == 0) {
                    Msg.send(p, "<gray>Uso: <white>/g [mensagem] <gray>- fala com todo o servidor.");
                    return true;
                }
                int cd = plugin.getConfig().getInt("chat.global-cooldown", 3);
                long now = System.currentTimeMillis();
                Long last = globalCooldown.get(p.getUniqueId());
                if (!p.hasPermission("gulosos.admin") && last != null && now - last < cd * 1000L) {
                    long left = (cd * 1000L - (now - last) + 999) / 1000;
                    Msg.send(p, "<red>Espera <white><seg></white> s para usares o /g outra vez.", Msg.p("seg", left));
                    return true;
                }
                ChatGuard.Result guard = plugin.chatGuard().process(p, String.join(" ", args));
                if (!guard.allowed()) {
                    Msg.send(p, "<red><m>", Msg.p("m", guard.reason()));
                    return true;
                }
                globalCooldown.put(p.getUniqueId(), now);
                Bukkit.getServer().sendMessage(Component.text("[G] ", NamedTextColor.GOLD)
                        .append(PlayerListener.head(plugin, p, p.displayName()))
                        .append(Component.text(": ", NamedTextColor.GRAY))
                        .append(Component.text(guard.text(), NamedTextColor.WHITE)));
            }
            case "estilotag" -> {
                int role = PlayerListener.roleIndex(p);
                if (role != 0 && role != 1) {
                    Msg.send(p, "<red>Só <gold>FOUNDER</gold> e <red>ADMIN</red> podem mudar o estilo da tag.");
                } else if (args.length == 0) {
                    plugin.menus().tagStyles(p);
                } else {
                    String a = args[0].toLowerCase();
                    String st = (a.equals("padrao") || a.equals("padrão") || a.equals("default")) ? "padrao" : ClanStyle.parse(args);
                    if (st == null) {
                        Msg.send(p, "<gray>Uso: <white>/estilotag [padrao | cor | #hex | #hex #hex | animado]");
                        Msg.send(p, "<gray>Cores: <white><l>", Msg.p("l", String.join(", ", ClanStyle.COLORS.keySet())));
                        Msg.send(p, "<gray>Animados: <white><l>", Msg.p("l", String.join(", ", ClanStyle.ANIMATED)));
                    } else {
                        plugin.styles().setTag(p, st);
                        p.sendMessage(Msg.prefix().append(Msg.mm("<green>A tua tag: "))
                                .append(PlayerListener.rankTag(plugin, p, role, 0, true)));
                        Fx.successSound(p);
                    }
                }
            }
            case "estilo" -> {
                int role = PlayerListener.roleIndex(p);
                if (role != 0 && role != 1) {
                    Msg.send(p, "<red>Só <gold>FOUNDER</gold> e <red>ADMIN</red> podem usar os estilos de nome.");
                } else if (args.length == 0) {
                    plugin.menus().styles(p);
                } else {
                    NameStyle.Style st = NameStyle.find(args[0].toLowerCase());
                    if (st == null) {
                        StringBuilder ids = new StringBuilder();
                        for (NameStyle.Style s : NameStyle.STYLES) ids.append(ids.length() == 0 ? "" : ", ").append(s.id());
                        Msg.send(p, "<red>Estilo desconhecido. <gray>Estilos: <white><l>", Msg.p("l", ids.toString()));
                    } else {
                        plugin.styles().set(p, st.id());
                        p.sendMessage(Msg.prefix().append(Msg.mm("<gray>Estilo ativado: "))
                                .append(NameStyle.renderChat(st.id(), p.getName())));
                        Fx.successSound(p);
                    }
                }
            }
        }
        return true;
    }

    private boolean giveBlocks(CommandSender sender, String[] args) {
        if (!sender.hasPermission("gulosos.admin")) {
            Msg.send(sender, "<red>Sem permissão.");
            return true;
        }
        if (args.length < 3) {
            Msg.send(sender, "<gray>Uso: <white>/blocos dar <jogador> <quantidade>");
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
        if (target == null) {
            Msg.send(sender, "<red>Jogador não encontrado (tem de já ter entrado no servidor).");
            return true;
        }
        int amount;
        try {
            amount = Integer.parseInt(args[2]);
        } catch (NumberFormatException ex) {
            Msg.send(sender, "<red>Quantidade inválida.");
            return true;
        }
        plugin.claims().addBonus(target.getUniqueId(), amount);
        Msg.send(sender, "<green>Deste <white><a></white> blocos a <white><n></white>.",
                Msg.p("a", amount), Msg.p("n", target.getName()));
        Player online = target.getPlayer();
        if (online != null) {
            Msg.send(online, "<green>Recebeste <white><a></white> blocos de terreno!", Msg.p("a", amount));
            Fx.successSound(online);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String n = cmd.getName().toLowerCase();
        if (n.equals("estilo") && args.length == 1) {
            for (NameStyle.Style s : NameStyle.STYLES) if (s.id().startsWith(args[0].toLowerCase())) out.add(s.id());
        } else if (n.equals("estilotag") && args.length == 1) {
            List<String> all = new ArrayList<>(List.of("padrao"));
            all.addAll(ClanStyle.COLORS.keySet());
            all.addAll(ClanStyle.ANIMATED);
            for (String s : all) if (s.startsWith(args[0].toLowerCase())) out.add(s);
        } else if (n.equals("claim") && args.length == 1) {
            for (String s : List.of("confirmar", "cancelar")) if (s.startsWith(args[0].toLowerCase())) out.add(s);
        } else if (n.equals("blocos") && sender.hasPermission("gulosos.admin")) {
            if (args.length == 1 && "dar".startsWith(args[0].toLowerCase())) out.add("dar");
            if (args.length == 2 && args[0].equalsIgnoreCase("dar"))
                for (Player p : Bukkit.getOnlinePlayers())
                    if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) out.add(p.getName());
        }
        return out;
    }
}
