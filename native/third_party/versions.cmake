# Pinned native dependencies. Every archive is verified against its SHA-256 before use;
# a mismatch aborts the configure step. Bump version and hash together, and update
# THIRD_PARTY_LICENSES.md.

set(OPENSSL_VERSION 3.5.10)
set(OPENSSL_URL https://github.com/openssl/openssl/releases/download/openssl-${OPENSSL_VERSION}/openssl-${OPENSSL_VERSION}.tar.gz)
set(OPENSSL_SHA256 809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03)

set(CUPS_VERSION 2.4.20)
set(CUPS_URL https://github.com/OpenPrinting/cups/releases/download/v${CUPS_VERSION}/cups-${CUPS_VERSION}-source.tar.gz)
set(CUPS_SHA256 ab4d9cd7f3e58060091d2b24972223d6401675f11c49b65abf4f6ef31dea22ff)

set(LIBJPEG_TURBO_VERSION 3.2.1)
set(LIBJPEG_TURBO_URL https://github.com/libjpeg-turbo/libjpeg-turbo/releases/download/${LIBJPEG_TURBO_VERSION}/libjpeg-turbo-${LIBJPEG_TURBO_VERSION}.tar.gz)
set(LIBJPEG_TURBO_SHA256 c27ad72a68da151177929aa969ae773a2da5ac2af9ce946079314fdac8cece7f)
