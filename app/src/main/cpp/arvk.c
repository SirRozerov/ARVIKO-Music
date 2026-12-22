/*
 * Clave de Telegram de ARVIKO Music, escondida igual que en ARVIKO Shop.
 * - La clave va enmascarada con un flujo pseudoaleatorio y desordenada (clave.h, generado al compilar).
 * - Antes de darla, comprueba aquí mismo que el APK está firmado con la llave de ARVIKO.
 * - El método se registra en JNI_OnLoad (sin nombres Java_… a la vista) y la biblioteca va sin símbolos.
 * No la hace imposible de sacar (la app tiene que dársela a Telegram), solo más difícil.
 */
#include <jni.h>
#include <stdint.h>
#include <string.h>
#include "clave.h"

/* SHA-256 del certificado de firma de ARVIKO Music (público: sale en cada versión publicada). */
static const uint8_t FIRMA[32] = {
    0x39,0xec,0x42,0x64,0x1f,0x79,0x0d,0xd1,0x69,0xe6,0xaa,0xce,0x54,0x9e,0x7e,0x7e,
    0x8d,0xdb,0x3c,0x46,0x6c,0xc4,0xc1,0x65,0x97,0x3c,0x55,0x57,0xf5,0x3e,0x55,0xbb};

/* --- SHA-256 (FIPS 180-4), compacto --- */
typedef struct { uint32_t h[8]; uint8_t b[64]; uint64_t n; uint32_t k; } sha_t;
static const uint32_t K[64] = {
    0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,0xd807aa98,0x12835b01,
    0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,
    0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,
    0x06ca6351,0x14292967,0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
    0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,0x19a4c116,0x1e376c08,
    0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,
    0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2};
#define ROR(x,n) (((x)>>(n))|((x)<<(32-(n))))
static void sha_bloque(sha_t *s) {
    uint32_t w[64], a,b,c,d,e,f,g,h; int i;
    for (i = 0; i < 16; i++) w[i] = (uint32_t)s->b[4*i]<<24 | (uint32_t)s->b[4*i+1]<<16 | (uint32_t)s->b[4*i+2]<<8 | s->b[4*i+3];
    for (i = 16; i < 64; i++) {
        uint32_t s0 = ROR(w[i-15],7)^ROR(w[i-15],18)^(w[i-15]>>3), s1 = ROR(w[i-2],17)^ROR(w[i-2],19)^(w[i-2]>>10);
        w[i] = w[i-16] + s0 + w[i-7] + s1;
    }
    a=s->h[0];b=s->h[1];c=s->h[2];d=s->h[3];e=s->h[4];f=s->h[5];g=s->h[6];h=s->h[7];
    for (i = 0; i < 64; i++) {
        uint32_t t1 = h + (ROR(e,6)^ROR(e,11)^ROR(e,25)) + ((e&f)^(~e&g)) + K[i] + w[i];
        uint32_t t2 = (ROR(a,2)^ROR(a,13)^ROR(a,22)) + ((a&b)^(a&c)^(b&c));
        h=g; g=f; f=e; e=d+t1; d=c; c=b; b=a; a=t1+t2;
    }
    s->h[0]+=a;s->h[1]+=b;s->h[2]+=c;s->h[3]+=d;s->h[4]+=e;s->h[5]+=f;s->h[6]+=g;s->h[7]+=h;
}
static void sha256(const uint8_t *m, size_t len, uint8_t out[32]) {
    sha_t s = {{0x6a09e667,0xbb67ae85,0x3c6ef372,0xa54ff53a,0x510e527f,0x9b05688c,0x1f83d9ab,0x5be0cd19},{0},0,0};
    size_t i; int j;
    for (i = 0; i < len; i++) { s.b[s.k++] = m[i]; if (s.k == 64) { sha_bloque(&s); s.k = 0; } }
    s.n = (uint64_t)len * 8; s.b[s.k++] = 0x80;
    if (s.k > 56) { while (s.k < 64) s.b[s.k++] = 0; sha_bloque(&s); s.k = 0; }
    while (s.k < 56) s.b[s.k++] = 0;
    for (j = 7; j >= 0; j--) s.b[s.k++] = (uint8_t)(s.n >> (8*j));
    sha_bloque(&s);
    for (j = 0; j < 8; j++) { out[4*j]=s.h[j]>>24; out[4*j+1]=s.h[j]>>16; out[4*j+2]=s.h[j]>>8; out[4*j+3]=s.h[j]; }
}

/* --- Firma del APK, leída por JNI --- */
static int limpiar(JNIEnv *env) { if ((*env)->ExceptionCheck(env)) { (*env)->ExceptionClear(env); return 1; } return 0; }

static int firma_original(JNIEnv *env, jobject ctx) {
    jclass cCtx = (*env)->GetObjectClass(env, ctx);
    jobject pm = (*env)->CallObjectMethod(env, ctx, (*env)->GetMethodID(env, cCtx, "getPackageManager", "()Landroid/content/pm/PackageManager;"));
    jobject nombre = (*env)->CallObjectMethod(env, ctx, (*env)->GetMethodID(env, cCtx, "getPackageName", "()Ljava/lang/String;"));
    if (limpiar(env) || !pm || !nombre) return 0;
    jclass cVer = (*env)->FindClass(env, "android/os/Build$VERSION");
    jint sdk = (*env)->GetStaticIntField(env, cVer, (*env)->GetStaticFieldID(env, cVer, "SDK_INT", "I"));
    jclass cPm = (*env)->GetObjectClass(env, pm);
    jmethodID info = (*env)->GetMethodID(env, cPm, "getPackageInfo", "(Ljava/lang/String;I)Landroid/content/pm/PackageInfo;");
    if (limpiar(env) || !info) return 0;
    jobjectArray firmas = NULL;
    if (sdk >= 28) {
        jobject pi = (*env)->CallObjectMethod(env, pm, info, nombre, (jint)0x08000000); /* GET_SIGNING_CERTIFICATES */
        if (limpiar(env) || !pi) return 0;
        jobject si = (*env)->GetObjectField(env, pi, (*env)->GetFieldID(env, (*env)->GetObjectClass(env, pi), "signingInfo", "Landroid/content/pm/SigningInfo;"));
        if (limpiar(env) || !si) return 0;
        jclass cSi = (*env)->GetObjectClass(env, si);
        jmethodID varias = (*env)->GetMethodID(env, cSi, "hasMultipleSigners", "()Z");
        jmethodID historia = (*env)->GetMethodID(env, cSi, "getSigningCertificateHistory", "()[Landroid/content/pm/Signature;");
        if (limpiar(env) || !varias || !historia) return 0;
        if ((*env)->CallBooleanMethod(env, si, varias) || limpiar(env)) return 0;
        firmas = (*env)->CallObjectMethod(env, si, historia);
    } else {
        jobject pi = (*env)->CallObjectMethod(env, pm, info, nombre, (jint)0x40); /* GET_SIGNATURES */
        if (limpiar(env) || !pi) return 0;
        firmas = (*env)->GetObjectField(env, pi, (*env)->GetFieldID(env, (*env)->GetObjectClass(env, pi), "signatures", "[Landroid/content/pm/Signature;"));
    }
    if (limpiar(env) || !firmas) return 0;
    jsize n = (*env)->GetArrayLength(env, firmas);
    if (n < 1) return 0;
    jclass cSig = (*env)->FindClass(env, "android/content/pm/Signature");
    jmethodID aBytes = cSig ? (*env)->GetMethodID(env, cSig, "toByteArray", "()[B") : NULL;
    if (limpiar(env) || !aBytes) return 0;
    for (jsize i = 0; i < n; i++) {
        jobject f = (*env)->GetObjectArrayElement(env, firmas, i);
        if (limpiar(env) || !f) return 0;
        jbyteArray b = (*env)->CallObjectMethod(env, f, aBytes);
        (*env)->DeleteLocalRef(env, f);
        if (limpiar(env) || !b) return 0;
        jsize len = (*env)->GetArrayLength(env, b);
        jbyte *p = (*env)->GetByteArrayElements(env, b, NULL);
        if (!p) { (*env)->DeleteLocalRef(env, b); limpiar(env); return 0; }
        uint8_t d[32];
        sha256((const uint8_t *)p, (size_t)len, d);
        (*env)->ReleaseByteArrayElements(env, b, p, JNI_ABORT);
        (*env)->DeleteLocalRef(env, b);
        if (memcmp(d, FIRMA, 32) != 0) return 0;
    }
    return 1;
}

/* --- La clave: «api_id:api_hash», o null si no va incluida o el APK no es el original --- */
static uint32_t siguiente(uint32_t *x) { *x ^= *x << 13; *x ^= *x >> 17; *x ^= *x << 5; return *x; }

/* volatile: así el compilador no puede deshacer la máscara al compilar y dejar la clave en claro. */
static volatile uint32_t SEMILLA[3] = {ARVK_S, ARVK_T, ARVK_I};

/* Arma «api_id:api_hash» en texto (64 bytes); 0 si esta versión no lleva clave. */
static int armar(char texto[64]) {
    if (ARVK_N == 0) return 0;
    char hash[ARVK_N + 1];
    uint32_t x = SEMILLA[0] ^ SEMILLA[1];
    for (int k = 0; k < ARVK_N; k++) hash[ARVK_P[k]] = (char)(ARVK_V[k] ^ (uint8_t)siguiente(&x));
    hash[ARVK_N] = 0;
    uint32_t v = SEMILLA[2] ^ siguiente(&x);
    int n = 0, j = 0; char cifras[12];
    do { cifras[n++] = (char)('0' + v % 10); v /= 10; } while (v);
    while (n) texto[j++] = cifras[--n];
    texto[j++] = ':';
    memcpy(texto + j, hash, ARVK_N + 1);
    memset(hash, 0, sizeof hash);
    return 1;
}

static jstring clave(JNIEnv *env, jclass cls, jobject ctx) {
    (void)cls;
    char texto[64];
    if (ARVK_N == 0 || !firma_original(env, ctx) || !armar(texto)) return NULL;
    jstring r = (*env)->NewStringUTF(env, texto);
    memset(texto, 0, sizeof texto);
    return r;
}

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reservado) {
    (void)reservado;
    JNIEnv *env;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass c = (*env)->FindClass(env, "org/arviko/music/telegram/oficial/N");
    if (!c) { limpiar(env); return JNI_VERSION_1_6; }
    JNINativeMethod m[] = {{"k", "(Landroid/content/Context;)Ljava/lang/String;", (void *)clave}};
    if ((*env)->RegisterNatives(env, c, m, 1) != 0) limpiar(env);
    return JNI_VERSION_1_6;
}
