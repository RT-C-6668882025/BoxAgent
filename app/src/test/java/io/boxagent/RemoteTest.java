package io.boxagent;

import org.junit.Test;
import java.net.InetAddress;
import static org.junit.Assert.*;

public class RemoteTest {
    @Test public void overlayRangeOnly() throws Exception {
        for(String ip:new String[]{"100.64.0.1","100.127.255.254"})
            assertTrue(RemoteAddress.matches(InetAddress.getByName(ip)));
        for(String ip:new String[]{"100.63.255.255","100.128.0.0","192.168.1.2","8.8.8.8","::1"})
            assertFalse(RemoteAddress.matches(InetAddress.getByName(ip)));
    }
    @Test public void rememberedSessionExpiresAndCanBeRevoked() {
        Pairing pairing=new Pairing(0);
        String token=pairing.pair(pairing.code(1),1,true);
        assertTrue(pairing.valid(token,86400000));
        assertFalse(pairing.valid(token,1+30L*86400000));
        String fresh=pairing.pair(pairing.code(100),100,true);
        pairing.revoke();
        assertFalse(pairing.valid(fresh,101));
    }
}
