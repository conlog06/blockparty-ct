package de.crafterteam.blockparty.util;

import de.crafterteam.blockparty.game.Game;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.List;

/** Seitenleiste pro Spieler. */
public class Sidebar {
    private static final String OBJECTIVE = "blockparty";
    private final boolean enabled;

    public Sidebar(boolean enabled) {
        this.enabled = enabled;
    }

    public void update(Player p, Game game) {
        if (!enabled) return;
        List<String> lines = game.sidebar(p);
        Scoreboard board = p.getScoreboard();
        Objective objective = board.getObjective(OBJECTIVE);
        if (objective == null) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            objective = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY, Msg.mm("<gradient:#ff5fa2:#ffb347><bold>BLOCKPARTY"));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank());
            p.setScoreboard(board);
        }
        int count = Math.min(lines.size(), 15);
        for (int i = 0; i < count; i++) {
            Score score = objective.getScore("line" + i);
            score.setScore(count - i);
            score.customName(Msg.mm(lines.get(i)));
        }
        for (int i = count; i < 15; i++) board.resetScores("line" + i);
    }

    public void remove(Player p) {
        if (enabled && p.getScoreboard().getObjective(OBJECTIVE) != null) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }
}
