/*
 * Connects to a TLS server through the patched libcups client and reports what happened:
 *
 *   tls_policy_test <host> <port> <none|accept|reject>
 *
 * Prints one line, "connected=<0|1> calls=<n> pem=<0|1> host_ok=<0|1> chain=<n>", where "calls"
 * is how many times the server-certificate callback ran. Exit status is 0 unless the program
 * itself misbehaved; the driver script decides pass or fail.
 */

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include <cups/cups.h>
#include <cups/http.h>

#include "http-private.h"

static int g_calls = 0;
static int g_pem = 0;
static int g_host_ok = 0;
static int g_chain = 0;
static int g_verdict = 0;
static const char *g_expected_host = NULL;

static int server_cert_cb(http_t *http, void *tls, cups_array_t *certs, void *user_data) {
    http_credential_t *credential;
    char host[256];

    (void)tls;
    (void)user_data;
    g_calls++;

    g_chain = cupsArrayCount(certs);
    credential = cupsArrayFirst(certs);
    if (credential && credential->datalen > 27 &&
        strncmp((const char *)credential->data, "-----BEGIN CERTIFICATE-----", 27) == 0) {
        g_pem = 1;
    }
    if (httpGetHostname(http, host, sizeof(host)) && g_expected_host &&
        strcmp(host, g_expected_host) == 0) {
        g_host_ok = 1;
    }
    return g_verdict;
}

int main(int argc, char **argv) {
    http_t *http;

    if (argc != 4) {
        fprintf(stderr, "usage: %s host port none|accept|reject\n", argv[0]);
        return 2;
    }
    g_expected_host = argv[1];

    /* Same policy as ipp_connect() in ipphelper.c */
    _httpTLSSetOptions(_HTTP_TLS_NONE, _HTTP_TLS_1_2, _HTTP_TLS_MAX);

    if (strcmp(argv[3], "accept") == 0) {
        g_verdict = 0;
        cupsSetServerCertCB(server_cert_cb, NULL);
    } else if (strcmp(argv[3], "reject") == 0) {
        g_verdict = -1;
        cupsSetServerCertCB(server_cert_cb, NULL);
    }

    http = httpConnect2(argv[1], atoi(argv[2]), NULL, AF_UNSPEC, HTTP_ENCRYPTION_ALWAYS, 1, 5000,
                        NULL);
    printf("connected=%d calls=%d pem=%d host_ok=%d chain=%d\n", http != NULL, g_calls, g_pem,
           g_host_ok, g_chain);
    if (http) {
        httpClose(http);
    }
    return 0;
}
