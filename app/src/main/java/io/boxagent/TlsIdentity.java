package io.boxagent;
import java.io.*;
import java.security.*;
import java.security.cert.*;
import java.security.spec.*;
import java.nio.charset.StandardCharsets;
import javax.security.auth.x500.X500Principal;

/** A per-device self-signed server identity. The caller encrypts the PKCS#8 key. */
final class TlsIdentity {
 static byte[] der(int tag,byte[]... parts)throws IOException{
  ByteArrayOutputStream body=new ByteArrayOutputStream(),out=new ByteArrayOutputStream();
  for(byte[] p:parts)body.write(p);
  int size=body.size();out.write(tag);
  if(size<128)out.write(size);else{int count=(32-Integer.numberOfLeadingZeros(size)+7)/8;out.write(128|count);for(int i=count-1;i>=0;i--)out.write(size>>>(8*i));}
  body.writeTo(out);return out.toByteArray();
 }
 static byte[][] create()throws Exception{
  KeyPairGenerator g=KeyPairGenerator.getInstance("EC");g.initialize(new ECGenParameterSpec("secp256r1"));KeyPair kp=g.generateKeyPair();
  byte[] alg=der(48,der(6,new byte[]{42,(byte)134,72,(byte)206,61,4,3,2}));
  byte[] name=new X500Principal("CN=BoxAgent").getEncoded();
  byte[] validity=der(48,der(23,"240101000000Z".getBytes(StandardCharsets.US_ASCII)),der(23,"491231235959Z".getBytes(StandardCharsets.US_ASCII)));
  byte[] serial=new java.math.BigInteger(120,new SecureRandom()).add(java.math.BigInteger.ONE).toByteArray();
  byte[] tbs=der(48,der(2,serial),alg,name,validity,name,kp.getPublic().getEncoded());
  Signature signer=Signature.getInstance("SHA256withECDSA");signer.initSign(kp.getPrivate());signer.update(tbs);
  byte[] cert=der(48,tbs,alg,der(3,new byte[]{0},signer.sign()));
  ((X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(cert))).verify(kp.getPublic());
  return new byte[][]{kp.getPrivate().getEncoded(),cert};
 }
}
