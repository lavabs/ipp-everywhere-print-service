/*
 * CUPS configuration for the Android client library build.
 *
 * Only the IPP/HTTP client core of CUPS 2.4.x is built (see
 * native/third_party/Dependencies.cmake). All filesystem locations point at a
 * path that does not exist so the library never reads ambient configuration
 * (client.conf, ~/.cups, locale catalogues) on the device.
 */

#ifndef _CUPS_CONFIG_H_
#define _CUPS_CONFIG_H_

#define CUPS_SVERSION "CUPS v2.4.20"
#define CUPS_MINIMAL "CUPS/2.4.20"
#define CUPS_LITE 0

#define CUPS_DEFAULT_USER "lp"
#define CUPS_DEFAULT_GROUP "sys"
#define CUPS_DEFAULT_SYSTEM_GROUPS "sys root system"
#define CUPS_DEFAULT_PRINTOPERATOR_AUTH "@SYSTEM"
#define CUPS_DEFAULT_SYSTEM_AUTHKEY "system.print.admin"
#define CUPS_DEFAULT_CONFIG_FILE_PERM 0640
#define CUPS_DEFAULT_LOG_FILE_PERM 0644
#define CUPS_DEFAULT_LOG_LEVEL "warn"
#define CUPS_DEFAULT_ACCESS_LOG_LEVEL "actions"
#define CUPS_DEFAULT_MAX_LOG_SIZE "1m"
#define CUPS_DEFAULT_FATAL_ERRORS "config"
#define CUPS_DEFAULT_BROWSING 0
#define CUPS_DEFAULT_BROWSE_LOCAL_PROTOCOLS ""
#define CUPS_DEFAULT_DEFAULT_SHARED 0
#define CUPS_DEFAULT_IPP_PORT 631
#define CUPS_DEFAULT_PRINTCAP "/nonexistent/printcap"
#define CUPS_DEFAULT_ERROR_POLICY "stop-printer"
#define CUPS_DEFAULT_PEER_CRED "off"
#define CUPS_DEFAULT_MAX_COPIES 9999
#define CUPS_DEFAULT_GSSSERVICENAME ""
#define CUPS_DEFAULT_DOMAINSOCKET "/nonexistent/cups.sock"

#define CUPS_BINDIR "/nonexistent"
#define CUPS_CACHEDIR "/nonexistent"
#define CUPS_DATADIR "/nonexistent"
#define CUPS_DOCROOT "/nonexistent"
#define CUPS_LOCALEDIR "/nonexistent"
#define CUPS_LOGDIR "/nonexistent"
#define CUPS_REQUESTS "/nonexistent"
#define CUPS_SBINDIR "/nonexistent"
#define CUPS_SERVERBIN "/nonexistent"
#define CUPS_SERVERROOT "/nonexistent"
#define CUPS_STATEDIR "/nonexistent"

#define HAVE_LIBZ 1
#define HAVE_INFLATECOPY 1
#define HAVE_STDINT_H 1
#define HAVE_LONG_LONG 1
#define HAVE_STRTOLL 1
#define HAVE_STRDUP 1
#define HAVE_STRLCAT 1
#define HAVE_STRLCPY 1
#define HAVE_GETEUID 1
#define HAVE_SNPRINTF 1
#define HAVE_VSNPRINTF 1
#define HAVE_SIGACTION 1
#define HAVE_WAITPID 1
#define HAVE_MALLOC_H 1
#define HAVE_LANGINFO_H 1
#define HAVE_TM_GMTOFF 1
#define HAVE_TIMEGM 1
#define HAVE_GETADDRINFO 1
#define HAVE_GETNAMEINFO 1
#define HAVE_HSTRERROR 1
#define HAVE_PTHREAD_H 1
#define HAVE_POLL 1
#define HAVE_DLFCN_H 1
#define HAVE_SYS_PARAM_H 1
#define HAVE_SYS_IOCTL_H 1
#define HAVE_RANDOM 1

#define HAVE_TLS 1
#define HAVE_OPENSSL 1

#ifdef HAVE_LONG_LONG
#  define CUPS_LLFMT "%lld"
#  define CUPS_LLCAST (long long)
#else
#  define CUPS_LLFMT "%ld"
#  define CUPS_LLCAST (long)
#endif

#ifdef HAVE_RANDOM
#  define CUPS_RAND() random()
#  define CUPS_SRAND(v) srandom(v)
#else
#  define CUPS_RAND() rand()
#  define CUPS_SRAND(v) srand(v)
#endif

#endif /* !_CUPS_CONFIG_H_ */
