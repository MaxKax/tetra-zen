package io.github.maxkax.tetrazen.core;

import java.util.concurrent.Executor;

public final class BotDuel extends Duel {
    private final Game[] games = new Game[2];
    private final Options opt;
    private final int stage;
    private final Rng rng;
    private final Executor background;
    private Bot bot;

    public BotDuel(
            int stage,
            int winsNeeded,
            Options opt,
            String me,
            String opponent,
            long seed,
            Executor background) {
        super(winsNeeded, me, opponent);
        this.stage = stage;
        this.opt = opt;
        this.background = background;
        rng = new Rng(seed);
        startNextRound();
    }

    /** Takes over a round from a replay, the bot continues for the opponent. */
    public BotDuel(
            int stage,
            Game me,
            Game opponent,
            Options opt,
            String[] names,
            long seed,
            Executor background) {
        super(1, names[0], names[1]);
        this.stage = stage;
        this.opt = opt;
        this.background = background;
        rng = new Rng(seed);
        Options o = Bot.options();
        for (int i = 0; i < Options.SIZE_ALL; i++) opponent.opt.set(i, o.values()[i]);
        opponent.optionsChanged();
        opponent.setDirection(0);
        opponent.setSoftDrop(false);
        me.setDirection(0);
        me.setSoftDrop(false);
        replay.continued = true;
        begin(me, opponent);
    }

    private void begin(Game me, Game opponent) {
        games[0] = me;
        games[1] = opponent;
        me.setAttackSink(opponent::receive);
        opponent.setAttackSink(me::receive);
        bot = new Bot(stage, rng.next(), background);
        state = RUNNING;
        countdown = COUNTDOWN_MS;
    }

    @Override
    public Game game(int i) {
        return games[i];
    }

    private void startNextRound() {
        long seed = rng.next();
        begin(new Game(Mode.VS, opt, seed), new Game(Mode.VS, Bot.options(), seed));
    }

    public void requestRematch() {
        newMatch();
        startNextRound();
    }

    @Override
    public void advance(int ms) {
        for (int i = 0; i < ms; i++) {
            if (countdown > 0) {
                countdown--;
                continue;
            }
            if (state == ROUND_OVER && --waitTime <= 0) startNextRound();
            if (state != RUNNING || countdown > 0) continue;
            bot.step(games[1]);
            games[0].step(1);
            games[1].step(1);
            boolean a = games[0].end() != Game.RUNNING, b = games[1].end() != Game.RUNNING;
            if (a || b) roundOver(a && b ? -1 : a ? 1 : 0);
        }
    }
}
