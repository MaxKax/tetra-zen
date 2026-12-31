package io.github.maxkax.tetrazen.core;

/** Replays a log, even one that is still growing (LAN opponent). */
public final class LogPlayer {
    public final InputLog log;
    private Game game;
    private int next;

    /** Runs the beginning from TETR.IO as long as it lasts. */
    private TetrioGame prelude;

    public LogPlayer(InputLog log) {
        this.log = log;
        game = log.newGame();
        game.setLog(null);
        if (log.prelude != null) {
            prelude = new TetrioGame(log.prelude);
            game.adopt(prelude);
        }
    }

    /** Continues from an earlier snapshot. */
    LogPlayer(InputLog log, Game game, int next) {
        this.log = log;
        this.game = game;
        this.next = next;
    }

    LogPlayer copy() {
        LogPlayer a = new LogPlayer(log, game.copy(false), next);
        if (prelude != null) a.prelude = prelude.copy();
        return a;
    }

    public Game game() {
        return game;
    }

    /** Runs up to game time t. */
    public void runTo(int t) {
        while (prelude != null && game.time() < Math.min(t, log.preludeUntil)) {
            int z = game.time() + 1, target = log.frames(z);
            if (prelude.frame < target) {
                while (prelude.frame < target) prelude.tick();
                game.prelude(z, Game.RUNNING);
                game.adopt(prelude);
            }
            game.prelude(z, z == log.preludeUntil ? log.preludeEnd : Game.RUNNING);
        }
        if (prelude != null && game.time() < log.preludeUntil) return;
        prelude = null;
        while (true) {
            while (next < log.count && log.time[next] <= game.time()) log.play(game, next++);
            if (game.time() >= t || game.end() != Game.RUNNING) return;
            game.step(1);
        }
    }

    /** Game to continue playing. Its log starts with the inputs so far. */
    Game takeOverGame() {
        Game s = game.copy(false);
        InputLog rest = log.until(next);
        rest.shorten(s.time());
        s.setLog(rest);
        return s;
    }
}
