package pl.tvplayer;

import java.io.*;
import java.security.*;
import java.security.cert.Certificate;
import java.security.spec.AlgorithmParameterSpec;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.*;

/** Stands in for the device's key store, which does not exist on the build machine. */
public final class FakeKeyStore extends Provider {
    static final Map<String,Key> KEYS=new ConcurrentHashMap<>();
    private FakeKeyStore() { super("AndroidKeyStore",1.0,"test"); put("KeyStore.AndroidKeyStore",Store.class.getName()); put("KeyGenerator.AES",Generator.class.getName()); }
    static void install() { if(Security.getProvider("AndroidKeyStore")==null) Security.addProvider(new FakeKeyStore()); }
    public static final class Generator extends KeyGeneratorSpi {
        private String alias="";
        @Override protected void engineInit(SecureRandom random) {}
        @Override protected void engineInit(int size,SecureRandom random) {}
        @Override protected void engineInit(AlgorithmParameterSpec spec,SecureRandom random) { alias=((android.security.keystore.KeyGenParameterSpec)spec).getKeystoreAlias(); }
        @Override protected SecretKey engineGenerateKey() { byte[] bytes=new byte[32]; new Random(alias.hashCode()).nextBytes(bytes); SecretKey key=new javax.crypto.spec.SecretKeySpec(bytes,"AES"); KEYS.put(alias,key); return key; }
    }
    public static final class Store extends KeyStoreSpi {
        @Override public Key engineGetKey(String alias,char[] password) { return KEYS.get(alias); }
        @Override public Certificate[] engineGetCertificateChain(String alias) { return null; }
        @Override public Certificate engineGetCertificate(String alias) { return null; }
        @Override public Date engineGetCreationDate(String alias) { return new Date(0); }
        @Override public void engineSetKeyEntry(String alias,Key key,char[] password,Certificate[] chain) { KEYS.put(alias,key); }
        @Override public void engineSetKeyEntry(String alias,byte[] key,Certificate[] chain) { throw new UnsupportedOperationException(); }
        @Override public void engineSetCertificateEntry(String alias,Certificate certificate) { throw new UnsupportedOperationException(); }
        @Override public void engineDeleteEntry(String alias) { KEYS.remove(alias); }
        @Override public Enumeration<String> engineAliases() { return Collections.enumeration(KEYS.keySet()); }
        @Override public boolean engineContainsAlias(String alias) { return KEYS.containsKey(alias); }
        @Override public int engineSize() { return KEYS.size(); }
        @Override public boolean engineIsKeyEntry(String alias) { return KEYS.containsKey(alias); }
        @Override public boolean engineIsCertificateEntry(String alias) { return false; }
        @Override public String engineGetCertificateAlias(Certificate certificate) { return null; }
        @Override public void engineStore(OutputStream out,char[] password) {}
        @Override public void engineLoad(InputStream in,char[] password) {}
    }
}
