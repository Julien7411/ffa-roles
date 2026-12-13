package fr.ffaroles;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Scoreboard latéral : rôle, kills, morts, série. */
public class Board {
    private final FFARoles plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    public Board(FFARoles plugin) {
        this.plugin = plugin;
    }

    public void update(Player p) {
        Scoreboard sb = boards.computeIfAbsent(p.getUniqueId(), k -> {
            Scoreboard s = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = s.registerNewObjective("ffa", Criteria.DUMMY, Msg.c("<gold><bold>⚔ FFA ⚔"));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            return s;
        });
        Objective o = sb.getObjective("ffa");
        if (o == null) return;
        for (String entry : new ArrayList<>(sb.getEntries())) sb.resetScores(entry);

        StatsManager.Stats st = plugin.stats().get(p);
        Role r = plugin.roles().get(st.role);
        String[] lines = {
                "§7 ",
                "§fRôle : §e" + (r != null ? r.name() : "-"),
                "§fKills : §a" + st.kills,
                "§fMorts : §c" + st.deaths,
                "§fSérie : §6" + st.streak,
                "§8 ",
                "§fJoueurs : §b" + Bukkit.getOnlinePlayers().size()
        };
        int score = lines.length;
        for (String l : lines) o.getScore(l).setScore(score--);
        if (p.getScoreboard() != sb) p.setScoreboard(sb);
    }

    public void remove(Player p) {
        boards.remove(p.getUniqueId());
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }
}
