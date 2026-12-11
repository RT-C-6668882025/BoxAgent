package io.boxagent;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
public class CoreTest {
 @Rule public TemporaryFolder temp=new TemporaryFolder();
 @Test public void pairingRotatesExpiresAndRevokes(){
  Pairing p=new Pairing(0);String pin=p.code(0),token=p.pair(pin,50);
  assertNotNull(token);assertTrue(p.valid(token,100));assertFalse(p.valid(token,43200050));
  assertFalse(p.valid("invalid",200));p.revoke();assertFalse(p.valid(token,200));
 }
 @Test public void rateLimitIncludesCorrectGuess(){
  Pairing p=new Pairing(0);for(int i=0;i<5;i++)assertNull(p.pair("wrong",10));
  assertNull(p.pair(p.code(15),15));assertNotNull(p.pair(p.code(60020),60020));
 }
 @Test public void workspaceRejectsTraversalAndPrivateNames()throws Exception{
  Workspace w=new Workspace(temp.newFolder());
  for(String name:Arrays.asList("../x","/x","a/b","a\\b",".hidden",""))assertThrows(IllegalArgumentException.class,()->w.resolve(name));
 }
 @Test public void writesAreAtomicAndCannotOverwrite()throws Exception{
  Workspace w=new Workspace(temp.newFolder());byte[] data={1,2,3};w.put("测试.txt",data);
  assertArrayEquals(data,w.read("测试.txt"));assertThrows(IllegalArgumentException.class,()->w.put("测试.txt",new byte[]{5}));
  w.remove("测试.txt");assertEquals(0,w.list().length);assertThrows(IOException.class,()->w.read("测试.txt"));
 }
 @Test public void symlinksCannotEscape()throws Exception{
  File dir=temp.newFolder(),outside=temp.newFile();Files.createSymbolicLink(new File(dir,"link").toPath(),outside.toPath());
  Workspace w=new Workspace(dir);assertThrows(IllegalArgumentException.class,()->w.read("link"));
 }
 @Test public void fileSizeIsBounded()throws Exception{
  Workspace w=new Workspace(temp.newFolder());assertThrows(IllegalArgumentException.class,()->w.put("x",new byte[2097153]));assertEquals(0,w.list().length);
 }
 @Test public void simultaneousUploadsHaveOneWinner()throws Exception{
  Workspace w=new Workspace(temp.newFolder());ExecutorService pool=Executors.newFixedThreadPool(2);
  Callable<Boolean> add=()->{try{w.put("x",new byte[]{7});return true;}catch(IllegalArgumentException e){return false;}};
  try{List<Future<Boolean>> r=pool.invokeAll(Arrays.asList(add,add));assertNotEquals(r.get(0).get(),r.get(1).get());assertEquals(1,w.list().length);}finally{pool.shutdownNow();}
 }
 @Test public void externalTokensAreIsolated(){Pairing web=new Pairing(0),mcp=new Pairing(0);String t=mcp.issue(1);assertFalse(web.valid(t,2));assertTrue(mcp.valid(t,2));}
}
