package io.github.maxkax.tetrazen.net;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Lan {
    public static final int PORT = 47821, SEARCH_PORT = 47820;
    static final int PROTOCOL = 2;
    static final String HELLO = "TETRAZEN", QUERY = "TETRAZEN?", REPLY = "TETRAZEN!";

    /** Reasons for a refusal. */
    public static final String VERSION = "version",
            BUSY = "busy",
            DECLINED = "declined",
            NO_ANSWER = "silent";

    private Lan() {}

    public static List<String> addresses() {
        List<String> l = new ArrayList<>();
        for (InterfaceAddress a : interfaces()) l.add(a.getAddress().getHostAddress());
        return l;
    }

    static List<InterfaceAddress> interfaces() {
        List<InterfaceAddress> l = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback() || n.isPointToPoint()) continue;
                for (InterfaceAddress a : n.getInterfaceAddresses())
                    if (a.getAddress() instanceof Inet4Address
                            && a.getAddress().isSiteLocalAddress()) l.add(a);
            }
        } catch (SocketException | NullPointerException e) { // none then
        }
        return l;
    }

    static List<InetAddress> broadcastAddresses() {
        List<InetAddress> l = new ArrayList<>();
        try {
            l.add(InetAddress.getByAddress(new byte[] {-1, -1, -1, -1}));
            l.add(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}));
        } catch (UnknownHostException e) {
            throw new AssertionError(e);
        }
        for (InterfaceAddress a : interfaces())
            if (a.getBroadcast() != null) l.add(a.getBroadcast());
        return l;
    }

    /** Parses "address" or "address:port". Returns null if it can't be an address. */
    public static Target target(String text) {
        String t = text.trim();
        int port = PORT, p = t.lastIndexOf(':');
        if (p >= 0 && (t.indexOf(':') == p || t.charAt(p - 1) == ']')) {
            try {
                port = Integer.parseInt(t.substring(p + 1));
            } catch (NumberFormatException e) {
                return null;
            }
            t = t.substring(0, p);
        }
        if (t.startsWith("[") && t.endsWith("]")) t = t.substring(1, t.length() - 1);
        return port < 1 || port > 65535 || !t.matches("[A-Za-z0-9.:%_-]{1,253}")
                ? null
                : new Target("", t, port);
    }

    public static final class Target {
        public final String name, address;
        public final int port;
        long seen = System.nanoTime();

        Target(String name, String address, int port) {
            this.name = name;
            this.address = address;
            this.port = port;
        }

        @Override
        public String toString() {
            return address + (port == PORT ? "" : ":" + port);
        }
    }
}
