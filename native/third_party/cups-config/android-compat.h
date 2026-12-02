/*
 * Force-included when building libcups for Android.
 *
 * bionic has no pthread_cancel(). Only _cupsThreadCancel() calls it, and nothing in the
 * IPP client path uses that. AOSP's libcups patches the call out the same way.
 */
#ifndef CUPS_ANDROID_COMPAT_H
#define CUPS_ANDROID_COMPAT_H
#define pthread_cancel(t) ((void)(t), 0)
#endif
