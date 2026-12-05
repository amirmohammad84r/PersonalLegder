#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef int32_t CCCryptorStatus;
typedef uint32_t CCAlgorithm;
typedef uint32_t CCOptions;
typedef uint32_t CCOperation;
typedef uint32_t CCPBKDFAlgorithm;
typedef uint32_t CCPseudoRandomAlgorithm;
typedef uint32_t CCHmacAlgorithm;

enum {
    kCCSuccess = 0,
    kCCParamError = -4300,
    kCCBufferTooSmall = -4301,
    kCCMemoryFailure = -4302,
    kCCAlignmentError = -4303,
    kCCDecodeError = -4304,
    kCCUnimplemented = -4305
};

enum {
    kCCEncrypt = 0,
    kCCDecrypt = 1
};

enum {
    kCCAlgorithmAES128 = 0,
    kCCAlgorithmAES = 0
};

enum {
    kCCOptionPKCS7Padding = 0x0001
};

enum {
    kCCBlockSizeAES128 = 16,
    kCCKeySizeAES256 = 32
};

enum {
    kCCPBKDF2 = 2
};

enum {
    kCCPRFHmacAlgSHA256 = 3
};

enum {
    kCCHmacAlgSHA256 = 2
};

CCCryptorStatus CCCrypt(
    CCOperation op,
    CCAlgorithm alg,
    CCOptions options,
    const void *key,
    size_t keyLength,
    const void *iv,
    const void *dataIn,
    size_t dataInLength,
    void *dataOut,
    size_t dataOutAvailable,
    size_t *dataOutMoved
);

int CCKeyDerivationPBKDF(
    CCPBKDFAlgorithm algorithm,
    const void *password,
    size_t passwordLen,
    const void *salt,
    size_t saltLen,
    CCPseudoRandomAlgorithm prf,
    unsigned rounds,
    void *derivedKey,
    size_t derivedKeyLen
);

void CCHmac(
    CCHmacAlgorithm algorithm,
    const void *key,
    size_t keyLength,
    const void *data,
    size_t dataLength,
    void *macOut
);

#ifdef __cplusplus
}
#endif
