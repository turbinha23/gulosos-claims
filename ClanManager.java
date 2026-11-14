package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Toda a logica dos clas. Os metodos que devolvem String devolvem null se correu bem, ou a mensagem de erro. */
public class ClanManager {

    public record Invite(String clanName, String inviter, long expires) {}

    private final GulososClaims plugin;
    private final File file;
    private final Map<String, Clan> clans = new LinkedHashMap<>();
    private final Map<UUID, Clan> byPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Invite> invites = new ConcurrentHashMap<>();
    private final Set<UUID> chatMode = ConcurrentHashMap.newKeySet();
    private boolean dirty = false;

    public ClanManager(GulososClaims plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "clas.yml");
        load();
    }

    // ---------- consultas ----------

    public Clan of(UUID id) { return byPlayer.get(id); }
    public Clan byName(String n) { return n == null ? null : clans.get(n.toLowerCase()); }
    public Collection<Clan> all() { return clans.values(); }

    public Clan byTag(String tag) {
        for (Clan c : clans.values()) if (c.tag.equalsIgnoreCase(tag)) return c;
        return null;
    }

    public Clan.Role roleOf(Clan c, UUID id) {
        Clan.Role r = c.members.get(id);
        return r == null ? Clan.Role.MEMBRO : r;
    }

    public int maxMembers() { return plugin.getConfig().getInt("clas.maximo-membros", 20); }

    public boolean inChatMode(UUID id) { return chatMode.contains(id); }

    public boolean toggleChat(UUID id) {
        if (chatMode.remove(id)) return false;
        chatMode.add(id);
        return true;
    }

    public void markDirty() { dirty = true; }

    // ---------- tag no chat / tablist ----------

    public Component tagOf(Clan c, int t, boolean chat) {
        Component styled = chat ? ClanStyle.renderChat(c.style, c.tag) : ClanStyle.render(c.style, c.tag, t);
        return Component.text("[", NamedTextColor.DARK_GRAY).append(styled).append(Component.text("]", NamedTextColor.DARK_GRAY));
    }

    /** Tag "[ABC]" do cla do jogador, ou null se nao tiver cla. */
    public Component tagComponent(UUID id, int t, boolean chat) {
        Clan c = byPlayer.get(id);
        return c == null ? null : tagOf(c, t, chat);
    }

    public void touch(Player p) {
        Clan c = byPlayer.get(p.getUniqueId());
        if (c != null && !p.getName().equals(c.names.get(p.getUniqueId()))) {
            c.names.put(p.getUniqueId(), p.getName());
            dirty = true;
        }
    }

    public void broadcast(Clan c, String mm, TagResolver... r) {
        for (UUID id : c.members.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) Msg.send(p, mm, r);
        }
    }

    // ---------- validacoes ----------

    private String validateName(String name) {
        int min = plugin.getConfig().getInt("clas.nome-min", 3), max = plugin.getConfig().getInt("clas.nome-max", 16);
        if (!name.matches("[A-Za-z0-9_]{" + min + "," + max + "}"))
            return "<red>O nome tem de ter " + min + " a " + max + " letras, números ou _ (sem espaços).";
        if (byName(name) != null) return "<red>Já existe um clã com esse nome.";
        return null;
    }

    public String validateTag(String tag, Clan self) {
        int min = plugin.getConfig().getInt("clas.tag-min", 2), max = plugin.getConfig().getInt("clas.tag-max", 5);
        if (!tag.matches("[A-Za-z0-9]{" + min + "," + max + "}"))
            return "<red>A tag tem de ter " + min + " a " + max + " letras ou números.";
        for (String banned : plugin.getConfig().getStringList("clas.tags-proibidas"))
            if (banned.equalsIgnoreCase(tag)) return "<red>Essa tag não é permitida.";
        Clan other = byTag(tag);
        if (other != null && other != self) return "<red>Essa tag já está a ser usada por outro clã.";
        return null;
    }

    // ---------- criar / dissolver ----------

    public String create(Player p, String name, String tag) {
        if (of(p.getUniqueId()) != null) return "<red>Já pertences a um clã. Usa <white>/clan sair<red> primeiro.";
        String err = validateName(name);
        if (err != null) return err;
        err = validateTag(tag, null);
        if (err != null) return err;
        Clan c = new Clan();
        c.name = name;
        c.tag = tag.toUpperCase();
        c.members.put(p.getUniqueId(), Clan.Role.LIDER);
        c.names.put(p.getUniqueId(), p.getName());
        clans.put(name.toLowerCase(), c);
        byPlayer.put(p.getUniqueId(), c);
        dirty = true;
        save();
        Bukkit.getServer().sendMessage(Msg.prefix()
                .append(Msg.mm("<white><n></white> criou o clã <gold><c2></gold> ", Msg.p("n", p.getName()), Msg.p("c2", c.name)))
                .append(tagOf(c, 0, true)));
        Fx.typewriter(plugin, p, Msg.glyph(Msg.LOGO_TITLE), "Clã criado!", NamedTextColor.GOLD);
        return null;
    }

    public String disband(Player p) {
        Clan c = of(p.getUniqueId());
        if (c == null) return "<red>Não pertences a nenhum clã.";
        if (roleOf(c, p.getUniqueId()) != Clan.Role.LIDER) return "<red>Só o líder pode dissolver o clã.";
        for (UUID id : new ArrayList<>(c.members.keySet())) {
            byPlayer.remove(id);
            chatMode.remove(id);
        }
        clans.remove(c.name.toLowerCase());
        dirty = true;
        save();
        Bukkit.getServer().sendMessage(Msg.prefix()
                .append(Msg.mm("<gray>O clã <white><n></white> foi dissolvido.", Msg.p("n", c.name))));
        return null;
    }

    // ---------- convites ----------

    public Invite inviteOf(UUID id) {
        Invite i = invites.get(id);
        if (i != null && i.expires() < System.currentTimeMillis()) { invites.remove(id); return null; }
        return i;
    }

    public String invite(Player actor, Player target) {
        Clan c = of(actor.getUniqueId());
        if (c == null) return "<red>Não pertences a nenhum clã.";
        if (roleOf(c, actor.getUniqueId()).nivel() < Clan.Role.OFICIAL.nivel()) return "<red>Precisas de ser <white>Oficial<red> ou superior para convidar.";
        if (of(target.getUniqueId()) != null) return "<red>Esse jogador já está num clã.";
        if (c.members.size() >= maxMembers()) return "<red>O clã está cheio (máx. " + maxMembers() + ").";
        long ttl = plugin.getConfig().getInt("clas.convite-expira-segundos", 60) * 1000L;
        invites.put(target.getUniqueId(), new Invite(c.name, actor.getName(), System.currentTimeMillis() + ttl));
        return null;
    }

    /** Cria o convite e avisa os dois jogadores (com botoes clicaveis para quem recebe). */
    public String inviteAndNotify(Player actor, Player target) {
        String err = invite(actor, target);
        if (err != null) return err;
        Clan c = of(actor.getUniqueId());
        Msg.send(actor, "<green>Convite enviado a <white><n></white>.", Msg.p("n", target.getName()));
        target.sendMessage(Msg.prefix().append(Msg.mm("<white><n></white> convidou-te para o clã <gold><c2></gold> ",
                Msg.p("n", actor.getName()), Msg.p("c2", c.name))).append(tagOf(c, 0, true)));
        Component yes = Component.text("[ACEITAR]", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/clan aceitar"))
                .hoverEvent(HoverEvent.showText(Component.text("Entrar no clã")));
        Component no = Component.text("[RECUSAR]", NamedTextColor.RED, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/clan recusar"))
                .hoverEvent(HoverEvent.showText(Component.text("Recusar o convite")));
        target.sendMessage(Msg.prefix().append(yes).append(Component.text("  ")).append(no));
        target.playSound(target.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
        return null;
    }

    public String accept(Player p) {
        Invite inv = inviteOf(p.getUniqueId());
        if (inv == null) return "<red>Não tens nenhum convite pendente (ou expirou).";
        Clan c = byName(inv.clanName());
        invites.remove(p.getUniqueId());
        if (c == null) return "<red>Esse clã já não existe.";
        if (of(p.getUniqueId()) != null) return "<red>Já pertences a um clã.";
        if (c.members.size() >= maxMembers()) return "<red>O clã está cheio.";
        c.members.put(p.getUniqueId(), Clan.Role.MEMBRO);
        c.names.put(p.getUniqueId(), p.getName());
        byPlayer.put(p.getUniqueId(), c);
        dirty = true;
        broadcast(c, "<green><n></green> entrou no clã!", Msg.p("n", p.getName()));
        return null;
    }

    public void decline(UUID id) { invites.remove(id); }

    // ---------- cargos ----------

    public String leave(Player p) {
        Clan c = of(p.getUniqueId());
        if (c == null) return "<red>Não pertences a nenhum clã.";
        if (roleOf(c, p.getUniqueId()) == Clan.Role.LIDER)
            return "<red>O líder não pode sair. Passa a liderança com <white>/clan lider <jogador><red> ou usa <white>/clan dissolver<red>.";
        c.members.remove(p.getUniqueId());
        byPlayer.remove(p.getUniqueId());
        chatMode.remove(p.getUniqueId());
        dirty = true;
        broadcast(c, "<yellow><n></yellow> saiu do clã.", Msg.p("n", p.getName()));
        return null;
    }

    public String kick(Player actor, Clan c, UUID target) {
        Clan.Role a = roleOf(c, actor.getUniqueId());
        if (a.nivel() < Clan.Role.OFICIAL.nivel()) return "<red>Precisas de ser <white>Oficial<red> ou superior.";
        if (!c.members.containsKey(target)) return "<red>Esse jogador não é do clã.";
        if (target.equals(actor.getUniqueId())) return "<red>Não te podes expulsar a ti. Usa <white>/clan sair<red>.";
        if (c.members.get(target).nivel() >= a.nivel()) return "<red>Só podes expulsar quem tem um cargo abaixo do teu.";
        String nome = c.nameOf(target);
        c.members.remove(target);
        byPlayer.remove(target);
        chatMode.remove(target);
        dirty = true;
        broadcast(c, "<red><n></red> foi expulso do clã por <white><a></white>.", Msg.p("n", nome), Msg.p("a", actor.getName()));
        Player online = Bukkit.getPlayer(target);
        if (online != null) Msg.send(online, "<red>Foste expulso do clã <white><cla></white>.", Msg.p("cla", c.name));
        return null;
    }

    public String promote(Player actor, Clan c, UUID target) {
        Clan.Role a = roleOf(c, actor.getUniqueId());
        if (a.nivel() < Clan.Role.VICE.nivel()) return "<red>Precisas de ser <white>Vice-líder<red> ou líder para promover.";
        Clan.Role t = c.members.get(target);
        if (t == null) return "<red>Esse jogador não é do clã.";
        if (t.nivel() >= a.nivel()) return "<red>Só podes promover quem tem um cargo abaixo do teu.";
        Clan.Role novo = t.up();
        if (novo.nivel() >= a.nivel()) return "<red>Não podes promover alguém ao teu cargo. Para passar a liderança usa <white>/clan lider<red>.";
        c.members.put(target, novo);
        dirty = true;
        broadcast(c, "<green><n></green> foi promovido a <gold><cargo></gold>.", Msg.p("n", c.nameOf(target)), Msg.p("cargo", novo.nome));
        return null;
    }

    public String demote(Player actor, Clan c, UUID target) {
        Clan.Role a = roleOf(c, actor.getUniqueId());
        if (a.nivel() < Clan.Role.VICE.nivel()) return "<red>Precisas de ser <white>Vice-líder<red> ou líder para despromover.";
        Clan.Role t = c.members.get(target);
        if (t == null) return "<red>Esse jogador não é do clã.";
        if (t.nivel() >= a.nivel()) return "<red>Só podes despromover quem tem um cargo abaixo do teu.";
        if (t == Clan.Role.MEMBRO) return "<red>Esse jogador já é o cargo mais baixo (use /clan expulsar).";
        Clan.Role novo = t.down();
        c.members.put(target, novo);
        dirty = true;
        broadcast(c, "<yellow><n></yellow> foi despromovido a <gold><cargo></gold>.", Msg.p("n", c.nameOf(target)), Msg.p("cargo", novo.nome));
        return null;
    }

    public String transfer(Player actor, UUID target) {
        Clan c = of(actor.getUniqueId());
        if (c == null) return "<red>Não pertences a nenhum clã.";
        if (roleOf(c, actor.getUniqueId()) != Clan.Role.LIDER) return "<red>Só o líder pode passar a liderança.";
        if (!c.members.containsKey(target) || target.equals(actor.getUniqueId())) return "<red>Escolhe outro membro do clã.";
        c.members.put(target, Clan.Role.LIDER);
        c.members.put(actor.getUniqueId(), Clan.Role.VICE);
        dirty = true;
        broadcast(c, "<gold><n></gold> é o novo líder do clã!", Msg.p("n", c.nameOf(target)));
        return null;
    }

    // ---------- definicoes ----------

    private String needVice(Player p, Clan c) {
        if (c == null) return "<red>Não pertences a nenhum clã.";
        if (roleOf(c, p.getUniqueId()).nivel() < Clan.Role.VICE.nivel()) return "<red>Precisas de ser <white>Vice-líder<red> ou líder.";
        return null;
    }

    public String toggleFriendlyFire(Player p, Clan c) {
        String err = needVice(p, c);
        if (err != null) return err;
        c.friendlyFire = !c.friendlyFire;
        dirty = true;
        broadcast(c, c.friendlyFire ? "<red>Fogo amigo <bold>ATIVADO</bold>: os membros podem lutar entre si." : "<green>Fogo amigo desativado.");
        return null;
    }

    public String setDescription(Player p, Clan c, String text) {
        String err = needVice(p, c);
        if (err != null) return err;
        if (text.length() > 60) return "<red>A descrição pode ter no máximo 60 caracteres.";
        c.description = text;
        dirty = true;
        return null;
    }

    public String changeTag(Player p, Clan c, String tag) {
        if (c == null) return "<red>Não pertences a nenhum clã.";
        if (roleOf(c, p.getUniqueId()) != Clan.Role.LIDER) return "<red>Só o líder pode mudar a tag.";
        String err = validateTag(tag, c);
        if (err != null) return err;
        c.tag = tag.toUpperCase();
        dirty = true;
        return null;
    }

    public String setStyle(Player p, Clan c, String style) {
        String err = needVice(p, c);
        if (err != null) return err;
        if (!ClanStyle.valid(style)) return "<red>Estilo inválido.";
        c.style = style;
        dirty = true;
        return null;
    }

    public String setHome(Player p, Clan c) {
        String err = needVice(p, c);
        if (err != null) return err;
        Location l = p.getLocation();
        c.homeWorld = l.getWorld().getName();
        c.hx = l.getX(); c.hy = l.getY(); c.hz = l.getZ();
        c.hyaw = l.getYaw(); c.hpitch = l.getPitch();
        dirty = true;
        return null;
    }

    public Location homeOf(Clan c) {
        if (!c.hasHome()) return null;
        World w = Bukkit.getWorld(c.homeWorld);
        return w == null ? null : new Location(w, c.hx, c.hy, c.hz, c.hyaw, c.hpitch);
    }

    // ---------- gravar / carregar ----------

    public void saveIfDirty() { if (dirty) save(); }

    public synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Clan c : clans.values()) {
            String p = "clas." + c.name.toLowerCase();
            y.set(p + ".nome", c.name);
            y.set(p + ".tag", c.tag);
            y.set(p + ".estilo", c.style);
            y.set(p + ".descricao", c.description);
            y.set(p + ".fogo-amigo", c.friendlyFire);
            y.set(p + ".criado", c.created);
            if (c.hasHome()) {
                y.set(p + ".home.mundo", c.homeWorld);
                y.set(p + ".home.x", c.hx); y.set(p + ".home.y", c.hy); y.set(p + ".home.z", c.hz);
                y.set(p + ".home.yaw", (double) c.hyaw); y.set(p + ".home.pitch", (double) c.hpitch);
            }
            List<String> list = new ArrayList<>();
            for (Map.Entry<UUID, Clan.Role> e : c.members.entrySet())
                list.add(e.getKey() + ":" + e.getValue().name() + ":" + c.nameOf(e.getKey()));
            y.set(p + ".membros", list);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Erro a guardar clas.yml: " + ex.getMessage());
        }
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("clas");
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            ConfigurationSection cs = s.getConfigurationSection(key);
            if (cs == null) continue;
            Clan c = new Clan();
            c.name = cs.getString("nome", key);
            c.tag = cs.getString("tag", "???");
            String st = cs.getString("estilo", "solid:#FFAA00");
            c.style = ClanStyle.valid(st) ? st : "solid:#FFAA00";
            c.description = cs.getString("descricao", "");
            c.friendlyFire = cs.getBoolean("fogo-amigo", false);
            c.created = cs.getLong("criado", System.currentTimeMillis());
            if (cs.isConfigurationSection("home")) {
                c.homeWorld = cs.getString("home.mundo");
                c.hx = cs.getDouble("home.x"); c.hy = cs.getDouble("home.y"); c.hz = cs.getDouble("home.z");
                c.hyaw = (float) cs.getDouble("home.yaw"); c.hpitch = (float) cs.getDouble("home.pitch");
            }
            for (String m : cs.getStringList("membros")) {
                String[] parts = m.split(":", 3);
                if (parts.length < 2) continue;
                try {
                    UUID id = UUID.fromString(parts[0]);
                    c.members.put(id, Clan.Role.valueOf(parts[1]));
                    if (parts.length == 3) c.names.put(id, parts[2]);
                    byPlayer.put(id, c);
                } catch (IllegalArgumentException ignored) {}
            }
            if (!c.members.isEmpty()) clans.put(c.name.toLowerCase(), c);
        }
        plugin.getLogger().info("Carregados " + clans.size() + " clas.");
    }
}
