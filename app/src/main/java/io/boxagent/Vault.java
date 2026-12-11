package io.boxagent;
import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.math.BigInteger;
import java.security.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;
import org.json.JSONObject;
final class Vault {
 final SharedPreferences prefs;
 final KeyStore store;
 String fingerprint;
 Vault(Context c)throws Exception{prefs=c.getSharedPreferences("vault",0);store=KeyStore.getInstance("AndroidKeyStore");store.load(null);}
 SSLContext tls()throws Exception{
  String alias="boxagent-local";
  byte[] certBytes,privateBytes;
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
  if(!prefs.contains("tlsCert")){
   byte[][] identity=TlsIdentity.create();certBytes=identity[1];privateBytes=identity[0];
   cipher.init(Cipher.ENCRYPT_MODE,secret());
   if(!prefs.edit().putString("tlsCert",enc(certBytes)).putString("tlsIv",enc(cipher.getIV())).putString("tlsPrivate",enc(cipher.doFinal(privateBytes))).commit())throw new java.io.IOException();
  }else{
   certBytes=Base64.decode(prefs.getString("tlsCert",""),0);
   cipher.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(prefs.getString("tlsIv",""),0)));
   privateBytes=cipher.doFinal(Base64.decode(prefs.getString("tlsPrivate",""),0));
  }
  final PrivateKey key=KeyFactory.getInstance("EC").generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(privateBytes));
  Arrays.fill(privateBytes,(byte)0);
  final java.security.cert.X509Certificate cert=(java.security.cert.X509Certificate)java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(new java.io.ByteArrayInputStream(certBytes));
  StringBuilder hex=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()))hex.append(String.format(Locale.US,"%02X",b));fingerprint=hex.toString();
  X509ExtendedKeyManager km=new X509ExtendedKeyManager(){
   public String chooseEngineServerAlias(String t,Principal[] p,SSLEngine e){return chooseServerAlias(t,p,null);}
   public String chooseServerAlias(String t,Principal[] p,java.net.Socket s){return "EC".equalsIgnoreCase(t)?alias:null;}
   public String[] getServerAliases(String t,Principal[] p){return "EC".equalsIgnoreCase(t)?new String[]{alias}:null;}
   public String chooseClientAlias(String[] t,Principal[] p,java.net.Socket s){return null;}
   public String[] getClientAliases(String t,Principal[] p){return null;}
   public java.security.cert.X509Certificate[] getCertificateChain(String a){return alias.equals(a)?new java.security.cert.X509Certificate[]{cert}:null;}
   public PrivateKey getPrivateKey(String a){return alias.equals(a)?key:null;}
  };
  SSLContext ssl=SSLContext.getInstance("TLS",org.conscrypt.Conscrypt.newProvider());ssl.init(new KeyManager[]{km},null,new SecureRandom());return ssl;
 }
 private SecretKey secret()throws Exception{
  String alias="boxagent.profiles";
  if(!store.containsAlias(alias)){KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");g.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());g.generateKey();}
  return (SecretKey)store.getKey(alias,null);
 }
 synchronized void save(JSONObject config)throws Exception{
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,secret());
  if(!prefs.edit().putString("iv",enc(c.getIV())).putString("data",enc(c.doFinal(config.toString().getBytes(StandardCharsets.UTF_8)))).commit())throw new java.io.IOException();
 }
 synchronized JSONObject load()throws Exception{
  String data=prefs.getString("data",null);if(data==null)return new JSONObject();
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),0)));
  return new JSONObject(new String(c.doFinal(Base64.decode(data,0)),StandardCharsets.UTF_8));
 }
 synchronized void wipe()throws Exception{if(!prefs.edit().clear().commit())throw new java.io.IOException();store.deleteEntry("boxagent.profiles");}
 private static String enc(byte[] b){return Base64.encodeToString(b,Base64.NO_WRAP);}
}
