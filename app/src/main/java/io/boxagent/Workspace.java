package io.boxagent;
import java.io.*;
import java.nio.file.*;
final class Workspace {
 private final File root;
 Workspace(File dir)throws IOException{root=dir.getCanonicalFile();if(!root.isDirectory()&&!root.mkdirs())throw new IOException();}
 File resolve(String name)throws IOException{
  if(name.isEmpty()||name.length()>120||name.equals(".")||name.equals("..")||name.startsWith(".")||name.contains("/")||name.contains("\\")||name.chars().anyMatch(c->c<32))throw new IllegalArgumentException("文件名无效");
  File f=new File(root,name);if(!root.equals(f.getCanonicalFile().getParentFile())||Files.isSymbolicLink(f.toPath()))throw new IllegalArgumentException("目录越界");return f;
 }
 synchronized File[] list()throws IOException{File[] f=root.listFiles(x->x.isFile()&&!x.getName().startsWith("."));if(f==null)throw new IOException();return f;}
 synchronized void put(String name,byte[] data)throws IOException{
  File target=resolve(name);if(data.length>2*1024*1024||target.exists())throw new IllegalArgumentException("文件过大或同名");
  File[] items=list();long total=0;for(File f:items)total+=f.length();if(items.length>=128||total+data.length>32*1024*1024)throw new IllegalArgumentException("目录已满");
  File tmp=File.createTempFile(".upload","",root);try{Files.write(tmp.toPath(),data);Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);}finally{tmp.delete();}
 }
 synchronized byte[] read(String name)throws IOException{return Files.readAllBytes(resolve(name).toPath());}
 synchronized void remove(String name)throws IOException{Files.delete(resolve(name).toPath());}
}
