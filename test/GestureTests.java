import io.github.maxkax.tetrazen.TouchGestures;
import io.github.maxkax.tetrazen.core.Game;

public class GestureTests extends TestBase {
    static class Target implements TouchGestures.Target {
        StringBuilder s = new StringBuilder();
        boolean soft;
        int wall = 99, pos;

        public boolean action(int a) {
            if (a == Game.RIGHT) {
                if (pos >= wall) return false;
                pos++;
            }
            if (a == Game.LEFT) pos--;
            s.append("LRrl8HD".charAt(a));
            return true;
        }

        public void softDrop(boolean on) {
            if (on != soft) s.append(on ? '[' : ']');
            soft = on;
        }
    }

    static void swipe(
            TouchGestures g, int id, float x1, float y1, float x2, float y2, int t0, int ms) {
        g.down(id, x1, y1, t0);
        for (int t = 8; t <= ms; t += 8)
            g.moveTo(id, x1 + (x2 - x1) * t / ms, y1 + (y2 - y1) * t / ms, t0 + t);
        g.liftFinger(id, x2, y2, t0 + ms);
    }

    static void gestures() {
        Target z = new Target();
        TouchGestures g = new TouchGestures(z);
        g.down(0, 50, 300, 0);
        g.liftFinger(0, 53, 304, 90);
        g.down(0, 350, 300, 200);
        g.liftFinger(0, 350, 300, 290);
        is("lr", z.s, "tap left/right");
        z.s.setLength(0);
        g.down(0, 50, 300, 1000);
        g.liftFinger(0, 50, 300, 1500);
        is("", z.s, "long press doesn't rotate");
        swipe(g, 0, 100, 300, 200, 310, 2000, 300);
        is("RRR", z.s, "100 dp = 3 cells");
        z.s.setLength(0);
        swipe(g, 0, 200, 300, 100, 340, 3000, 100);
        is("LLL", z.s, "diagonal, fast sideways");
        z.s.setLength(0);
        swipe(g, 0, 200, 300, 205, 400, 4000, 400);
        is("[]", z.s, "slowly down = soft drop");
        z.s.setLength(0);
        swipe(g, 0, 200, 300, 210, 450, 5000, 80);
        is("D", z.s.toString().replace("[]", ""), "fast down = hard drop");
        z.s.setLength(0);
        swipe(g, 0, 200, 300, 210, 380, 5500, 40);
        is("D", z.s.toString().replace("[]", ""), "short flick");
        z.s.setLength(0);
        swipe(g, 0, 200, 400, 200, 250, 6000, 80);
        is("", z.s, "nothing upwards");
        // Pulling back ends soft drop, moving sideways works afterwards
        z.s.setLength(0);
        g.down(0, 200, 300, 7000);
        for (int i = 1; i <= 50; i++) g.moveTo(0, 200, 300 + i, 7000 + i * 8);
        for (int i = 1; i <= 20; i++) g.moveTo(0, 200, 350 - i, 7400 + i * 8);
        is("[]", z.s, "pull back");
        for (int i = 1; i <= 40; i++) g.moveTo(0, 200 + i, 330, 7600 + i * 8);
        g.liftFinger(0, 240, 330, 8000);
        is("[]R", z.s, "then sideways");
        // Piece gone while dragging
        z.s.setLength(0);
        g.down(0, 200, 300, 9000);
        for (int i = 1; i <= 50; i++) g.moveTo(0, 200, 300 + i, 9000 + i * 8);
        g.pieceGone();
        for (int i = 1; i <= 20; i++) g.moveTo(0, 200, 350 + i * 12, 9400 + i * 8);
        g.liftFinger(0, 200, 590, 9570);
        is("[]", z.s, "doesn't affect the next one");
        // Hard drop distance counts from the start of the fast movement, the speed has to be right
        // as well
        g.hardDistance = 120;
        z.s.setLength(0);
        swipe(g, 0, 200, 300, 205, 400, 20000, 50);
        is("", z.s.toString().replace("[]", ""), "100 dp aren't enough");
        z.s.setLength(0);
        swipe(g, 0, 200, 300, 205, 440, 21000, 70);
        is("D", z.s.toString().replace("[]", ""), "140 dp are enough");
        z.s.setLength(0);
        swipe(g, 0, 200, 100, 205, 500, 22000, 1600);
        is("[]", z.s, "far but slow stays soft drop");
        z.s.setLength(0);
        g.down(0, 200, 100, 24000);
        for (int i = 1; i <= 50; i++) g.moveTo(0, 200, 100 + 3 * i, 24000 + i * 10);
        is("[", z.s, "slow");
        for (int i = 1; i <= 5; i++) g.moveTo(0, 200, 250 + 18 * i, 24500 + i * 8);
        is("[", z.s, "the slow part doesn't count");
        for (int i = 6; i <= 12; i++) g.moveTo(0, 200, 250 + 18 * i, 24500 + i * 8);
        g.liftFinger(0, 200, 466, 24600);
        is("[]D", z.s, "then far enough");
        g.hardDistance = 16;
        z.s.setLength(0);
        swipe(g, 0, 200, 300, 202, 322, 26000, 16);
        is("D", z.s.toString().replace("[]", ""), "short distance");
        g.hardDistance = 32;
        // Two fingers: one drags, the other one rotates
        z.s.setLength(0);
        g.down(0, 100, 300, 10000);
        g.moveTo(0, 140, 300, 10050);
        g.down(1, 350, 300, 10060);
        g.moveTo(0, 175, 300, 10090);
        g.liftFinger(1, 350, 300, 10120);
        g.liftFinger(0, 175, 300, 10130);
        is("RRr", z.s, "two fingers");
        // Wall: moving back reacts after one cell
        z = new Target();
        z.wall = 1;
        g = new TouchGestures(z);
        g.down(0, 100, 300, 0);
        g.moveTo(0, 200, 300, 100);
        g.moveTo(0, 300, 300, 200);
        g.moveTo(0, 265, 300, 300);
        is("RL", z.s, "wall");
        g.cancel();
        g.moveTo(0, 0, 0, 400);
        is("RL", z.s, "cancel");
    }
}
