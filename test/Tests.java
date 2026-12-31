/** Usage: java Tests <group> */
public class Tests {
    private static void run(String group) throws Exception {
        switch (group) {
            case "srs":
                RuleTests.srs();
                break;
            case "movement":
                RuleTests.movement();
                break;
            case "edge":
                RuleTests.topEdge();
                break;
            case "modes":
                RuleTests.modes();
                break;
            case "keys":
                RuleTests.keys();
                break;
            case "random":
                RuleTests.randomPlay();
                break;
            case "scoring":
                ScoringTests.scoring();
                break;
            case "zen":
                ScoringTests.zen();
                break;
            case "gestures":
                GestureTests.gestures();
                break;
            case "lessons":
                LessonTests.lessons();
                break;
            case "training":
                TrainingTests.training();
                break;
            case "replay":
                ReplayTests.replay();
                break;
            case "tetrio":
                TetrioTests.tetrio();
                break;
            case "vs":
                VsTests.vs();
                break;
            case "bot1":
                BotTests.levels(2, 6);
                break;
            case "bot2":
                BotTests.levels(7, 8);
                break;
            case "bot3":
                BotTests.levels(9, 9);
                break;
            case "bot4":
                BotTests.levels(10, 10);
                BotTests.extremes();
                break;
            case "lan":
                LanTests.lan();
                break;
            case "render":
                RenderTests.sound();
                RenderTests.ending();
                RenderTests.render();
                break;
            default:
                throw new IllegalArgumentException(group);
        }
    }

    public static void main(String[] a) throws Exception {
        run(a[0]);
        System.out.println(a[0] + ": " + TestBase.ok + " ok, " + TestBase.failed + " failed");
        if (TestBase.failed > 0) System.exit(1);
    }
}
