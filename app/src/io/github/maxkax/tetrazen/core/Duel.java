package io.github.maxkax.tetrazen.core;

/** Match over several rounds, 0 is me, 1 the opponent. */
public abstract class Duel {
    public static final int RUNNING = 0, ROUND_OVER = 1, MATCH_OVER = 2;
    public static final int COUNTDOWN_MS = 2100, PAUSE_MS = 3000;

    public int winsNeeded;
    public final int[] wins = new int[2];

    /** Winner of the last round, -1 = draw. */
    protected int winner = -1;

    protected int state = RUNNING;

    /** Time until the start, or after a round until the next one. */
    protected int countdown, waitTime;

    protected Replay replay;

    /** Attack, pieces and time of both sides over the whole match. */
    private final long[][] sum = new long[2][3];

    private final String me, opponent;

    protected Duel(int winsNeeded, String me, String opponent) {
        this.winsNeeded = winsNeeded;
        this.me = Replay.name(me);
        this.opponent = Replay.name(opponent);
        newMatch();
    }

    protected final void newMatch() {
        wins[0] = wins[1] = 0;
        sum[0] = new long[3];
        sum[1] = new long[3];
        replay = new Replay();
        replay.mode = Mode.VS;
        replay.date = System.currentTimeMillis();
        replay.names = new String[] {me, opponent};
    }

    public abstract Game game(int i);

    /** Advances by ms: countdown, game, pause between rounds. */
    public abstract void advance(int ms);

    public String name(int i) {
        return replay.names[i];
    }

    public int state() {
        return state;
    }

    public int winner() {
        return winner;
    }

    public int countdown() {
        return countdown;
    }

    public boolean isOpen() {
        return state == RUNNING && countdown <= 0;
    }

    /** Match so far, null until a round is finished. */
    public Replay replay() {
        return replay.rounds.isEmpty() ? null : replay;
    }

    protected InputLog log(int i) {
        return game(i).log();
    }

    protected final void roundOver(int who) {
        winner = who;
        if (who >= 0) wins[who]++;
        for (int i = 0; i < 2; i++) {
            Game s = game(i);
            sum[i][0] += s.attack().generated();
            sum[i][1] += s.placed();
            sum[i][2] += s.time();
        }
        replay.add(new Game[] {game(0), game(1)}, new InputLog[] {log(0), log(1)});
        replay.wins = wins.clone();
        replay.end = wins[0] > wins[1] ? Game.GOAL : Game.FULL;
        replay.time += Math.max(game(0).time(), game(1).time());
        replay.rows += game(0).lineCount();
        replay.score += game(0).attack().generated();
        state = Math.max(wins[0], wins[1]) >= winsNeeded ? MATCH_OVER : ROUND_OVER;
        waitTime = PAUSE_MS;
    }

    public double apm(int i) {
        return sum[i][2] == 0 ? 0 : sum[i][0] * 60000.0 / sum[i][2];
    }

    public double pps(int i) {
        return sum[i][2] == 0 ? 0 : sum[i][1] * 1000.0 / sum[i][2];
    }

    public static double attackPerMinute(Game s) {
        return s.time() == 0 ? 0 : s.attack().generated() * 60000.0 / s.time();
    }

    public static double piecesPerSecond(Game s) {
        return s.time() == 0 ? 0 : s.placed() * 1000.0 / s.time();
    }
}
