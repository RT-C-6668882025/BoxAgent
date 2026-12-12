package io.boxagent;
import java.security.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

final class Pairing {
 private final SecureRandom random=new SecureRandom();
 private final Map<String,Long> sessions=new HashMap<>();
 private String pin;
 private long pinEnd,blockedUntil;
 private int failures;
 Pairing(long now){rotate(now);}
 private void rotate(long now){pin=String.format(Locale.US,"%06d",random.nextInt(1000000));pinEnd=now+180000;}
 synchronized String code(long now){if(now>=pinEnd)rotate(now);return pin;}
 synchronized String pair(String guess,long now){return pair(guess,now,false);}
 synchronized String pair(String guess,long now,boolean remember){
  if(now<blockedUntil)return null;
  if(!equal(code(now),guess)){if(++failures>=5){blockedUntil=now+60000;failures=0;rotate(now);}return null;}
  failures=0;rotate(now);
  String token=issue(now);
  if(remember)sessions.put(token,now+30L*86400000);
  return token;
 }
 synchronized String issue(long now){sessions.values().removeIf(end->end<=now);
  if(sessions.size()>=12)sessions.clear();
  byte[] bytes=new byte[32];random.nextBytes(bytes);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  sessions.put(token,now+12*3600000L);return token;
 }
 synchronized boolean valid(String token,long now){Long end=sessions.get(token);return end!=null&&end>now;}
 synchronized void revoke(){sessions.clear();}
 private static boolean equal(String a,String b){return b!=null&&MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),b.getBytes(StandardCharsets.UTF_8));}
}
