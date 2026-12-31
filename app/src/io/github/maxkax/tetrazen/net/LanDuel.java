package io.github.maxkax.tetrazen.net;

import io.github.maxkax.tetrazen.core.Duel;
import io.github.maxkax.tetrazen.core.Game;
import io.github.maxkax.tetrazen.core.InputLog;
import io.github.maxkax.tetrazen.core.LogPlayer;
import io.github.maxkax.tetrazen.core.Mode;
import io.github.maxkax.tetrazen.core.Options;

import java.security.SecureRandom;

/**
 * LAN match. Each side runs its own board and sends its inputs, the other side replays them.
 * Attacks result from replaying. The host decides who won a round.
 */
public final class LanDuel extends Duel {
    /** How long a player may be away per round. */
    public static final int PATIENCE_MS = 60000;

    private static final int SEND_MS = 50, MAX_BEHIND_MS = 150, MAX_AHEAD_MS = 15000;
    public static final int NORMAL = 0, GAVE_UP = 1, GONE_AWAY = 2, ERROR = 3;

    private final Connection v;
    private final boolean host;
    private final Options opt;
    private Game me;
    private LogPlayer opponent;
    private int round, sentCount, sinceSend, opponentTime, missing;
    private boolean running,
            meAway,
            opponentAway,
            halted,
            meRematch,
            opponentWantsRematch,
            opponentLeft,
            endReported;
    private int reason, matchWinner = -1;

    /** Cause of ERROR, for debugging. */
    public RuntimeException error;

    public LanDuel(Connection v, boolean host, int winsNeeded, Options opt, String name) {
        super(winsNeeded, name, v.name);
        this.v = v;
        this.host = host;
        this.opt = opt;
        me = new Game(Mode.VS, opt, 1L);
        opponent = new LogPlayer(me.log());
        countdown = COUNTDOWN_MS;
        if (host) begin();
    }

    @Override
    public Game game(int i) {
        return i == 0 ? me : opponent.game();
    }

    @Override
    protected InputLog log(int i) {
        return i == 0 ? me.log() : opponent.log;
    }

    @Override
    public boolean isOpen() {
        return running && !isWaiting() && super.isOpen();
    }

    /** Connection lost or someone left the app. */
    public boolean isWaiting() {
        return state != MATCH_OVER && (!v.connected() || meAway || opponentAway);
    }

    /** Time left in ms until we stop waiting. */
    public int patience() {
        return Math.max(0, PATIENCE_MS - missing);
    }

    public int reason() {
        return reason;
    }

    /** 0 me, 1 opponent, -1 nobody. */
    public int matchWinner() {
        return matchWinner;
    }

    public boolean opponentAsksRematch() {
        return opponentWantsRematch;
    }

    public boolean hasOpponentLeft() {
        return opponentLeft || v.isClosed();
    }

    public void setAway(boolean away) {
        if (away == meAway || state == MATCH_OVER) return;
        meAway = away;
        v.send("P " + (away ? 1 : 0));
    }

    public void requestRematch() {
        if (state != MATCH_OVER || meRematch || hasOpponentLeft()) return;
        meRematch = true;
        v.send("R");
        rematch();
    }

    /** If the match is still running, the opponent wins. */
    public void leave() {
        if (state != MATCH_OVER) {
            v.send("G 0");
            endEarly(1, GAVE_UP);
        }
        v.send("B");
        v.close();
    }

    @Override
    public void advance(int ms) {
        try {
            for (String z; (z = v.next()) != null; ) read(z);
        } catch (RuntimeException e) {
            error = e;
            // Nonsense from the other side, no point in going on.
            endEarly(-1, ERROR);
            opponentLeft = true;
            v.close();
        }
        if (state == MATCH_OVER) return;
        if (isWaiting()) {
            halted = true;
            missing += ms;
            if (missing < PATIENCE_MS) return;
            if (opponentAway && v.connected()) v.send("G 1");
            endEarly(opponentAway ? 0 : meAway ? 1 : -1, GONE_AWAY);
            if (!v.connected()) {
                opponentLeft = true;
                v.close();
            }
            return;
        }
        if (halted) {
            halted = false;
            if (state == RUNNING) countdown = COUNTDOWN_MS;
        }
        if (!running) return;
        if (countdown > 0) {
            countdown -= ms;
            return;
        }
        if (state == ROUND_OVER) {
            if (host && (waitTime -= ms) <= 0) begin();
            return;
        }
        me.step(ms);
        followOpponent(ms);
        sinceSend += ms;
        if (sinceSend >= SEND_MS || me.end() != Game.RUNNING) transmit();
        if (host) decide();
    }

    /** Plays the opponent's inputs evenly and never beyond what is known. */
    private void followOpponent(int ms) {
        opponent.runTo(
                Math.min(
                        opponentTime,
                        Math.max(opponent.game().time() + ms, opponentTime - MAX_BEHIND_MS)));
    }

    private void transmit() {
        sinceSend = 0;
        int n = me.log().size();
        if (n > sentCount) {
            // Avoid long lines if a lot has piled up.
            v.send("E " + round + " " + me.time() + " " + me.log().inputs(sentCount));
            sentCount = n;
        } else if (me.end() == Game.RUNNING) v.sendTransient("T " + round + " " + me.time());
        if (me.end() != Game.RUNNING && !endReported) {
            endReported = true;
            v.send("T " + round + " " + me.time());
        }
    }

    private void decide() {
        boolean a = me.end() != Game.RUNNING, b = opponent.game().end() != Game.RUNNING;
        if (!a && !b) return;
        // Whoever topped out first loses. For that we have to know how far the other one got.
        if (a && !b && opponentTime <= me.time()) return;
        if (a && !b && opponent.game().time() <= me.time()) {
            opponent.runTo(me.time() + 1);
            b = opponent.game().end() != Game.RUNNING;
        }
        int d = a && b ? Integer.compare(opponent.game().time(), me.time()) : a ? 1 : -1;
        int who = d > 0 ? 1 : d < 0 ? 0 : -1;
        transmit();
        v.send("Z " + round + " " + (who < 0 ? -1 : 1 - who));
        ending(who);
    }

    private void ending(int who) {
        opponent.runTo(opponentTime);
        roundOver(who);
        if (state == MATCH_OVER) matchWinner = who;
    }

    private void endEarly(int who, int why) {
        if (state == MATCH_OVER) return;
        if (running && state == RUNNING && me.time() > 0) {
            if (why == ERROR) opponent.runTo(opponent.game().time());
            else opponent.runTo(opponentTime);
            if (why != ERROR) roundOver(who);
        }
        state = MATCH_OVER;
        reason = why;
        matchWinner = who;
        replay.end = who == 0 ? Game.GOAL : Game.FULL;
    }

    private void begin() {
        long seed = new SecureRandom().nextLong();
        launch(round + 1, seed);
        v.send(
                "S "
                        + round
                        + " "
                        + Long.toHexString(seed)
                        + " "
                        + winsNeeded
                        + " "
                        + me.log().optionsText());
    }

    private void launch(int number, long seed) {
        round = number;
        me = new Game(Mode.VS, opt, seed);
        sentCount = sinceSend = opponentTime = missing = 0;
        state = RUNNING;
        countdown = COUNTDOWN_MS;
        running = endReported = false;
    }

    private void startOpponent(String options) {
        opponent = new LogPlayer(InputLog.create(Mode.VS, me.log().seed, options));
        Game target = me;
        opponent.game().setAttackSink(target::receive);
        running = true;
    }

    private void rematch() {
        if (!meRematch || !opponentWantsRematch) return;
        meRematch = opponentWantsRematch = false;
        newMatch();
        reason = NORMAL;
        matchWinner = -1;
        // The result stays until the host announces the new round.
        if (host) begin();
    }

    private void read(String z) {
        String[] t = z.split(" ", 4);
        switch (t[0]) {
            case "S":
                {
                    String[] w = z.split(" ");
                    int number = Integer.parseInt(w[1]), needed = Integer.parseInt(w[3]);
                    if (host
                            || w.length != 5
                            || number != round + 1
                            || running && state == RUNNING
                            || needed < 1
                            || needed > 7) throw new IllegalArgumentException("start");
                    winsNeeded = needed;
                    launch(number, Long.parseUnsignedLong(w[2], 16));
                    startOpponent(w[4]);
                    v.send("O " + round + " " + me.log().optionsText());
                    break;
                }
            case "O":
                if (!host || running || Integer.parseInt(t[1]) != round)
                    throw new IllegalArgumentException("options");
                startOpponent(t[2]);
                break;
            case "E":
            case "T":
                {
                    int number = Integer.parseInt(t[1]), time = Integer.parseInt(t[2]);
                    if (number > round) throw new IllegalArgumentException("round");
                    if (number < round || !running || state != RUNNING) break;
                    if (time < opponentTime
                            || time > me.time() + MAX_AHEAD_MS + PATIENCE_MS * (halted ? 1 : 0))
                        throw new IllegalArgumentException(
                                "time " + time + " after " + opponentTime + " at " + me.time());
                    if (t[0].equals("E")) opponent.log.append(t[3], opponentTime, time);
                    opponentTime = time;
                    break;
                }
            case "Z":
                if (host || Integer.parseInt(t[1]) != round || !running || state == ROUND_OVER)
                    throw new IllegalArgumentException("result");
                if (state == RUNNING) ending(Math.max(-1, Math.min(1, Integer.parseInt(t[2]))));
                break;
            case "P":
                opponentAway = t[1].equals("1");
                break;
            case "G":
                endEarly(t[1].equals("1") ? 1 : 0, t[1].equals("1") ? GONE_AWAY : GAVE_UP);
                break;
            case "R":
                opponentWantsRematch = true;
                rematch();
                break;
            case "B":
                opponentLeft = true;
                endEarly(0, GAVE_UP);
                v.close();
                break;
            default:
                throw new IllegalArgumentException("message");
        }
    }
}
