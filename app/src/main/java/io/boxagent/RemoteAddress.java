package io.boxagent;

import java.net.Inet4Address;
import java.net.InetAddress;

final class RemoteAddress {
    static boolean matches(InetAddress address) {
        if (!(address instanceof Inet4Address)) return false;
        byte[] bytes = address.getAddress();
        return bytes[0] == 100 && (bytes[1] & 0xc0) == 0x40;
    }
}
