package io.github.connellite.proxy.client.rpc.dto;

/**
 * The PEM fields of the Manual certificate form, shared by the server certificate and site certificates.
 * The stored private key is never sent back; {@link #isPrivateKeySaved()} says that one exists.
 */
public interface PemMaterialGWT {

    String getCertificateChain();

    void setCertificateChain(String certificateChain);

    String getCertificatePath();

    void setCertificatePath(String certificatePath);

    String getPrivateKey();

    void setPrivateKey(String privateKey);

    String getPrivateKeyPath();

    void setPrivateKeyPath(String privateKeyPath);

    boolean isPrivateKeySaved();

    void setPrivateKeySaved(boolean privateKeySaved);
}
