#import "LayaNowPlayingLaunch.h"
#import <dlfcn.h>
#import <mach-o/dyld.h>

// Same launch-association repair as BitChord, invoked directly by our own audio
// engine instead of swizzling MediaPlayer. The optional SPI is resolved at runtime.
// ABI: WebKit Source/WebCore/platform/cocoa/MediaRemoteSoftLink.h
// https://github.com/WebKit/WebKit/blob/main/Source/WebCore/platform/cocoa/MediaRemoteSoftLink.h
static void *(*LayaLocalOrigin)(void);
static void (*LayaSetParent)(void *, CFStringRef);
static NSString *LayaInstalledBundleID;
static BOOL LayaAssociationFailed;
static NSUInteger LayaAssociationRequests;
static BOOL LayaOriginMissing;
/// Tests stand in for the signed App ID; nil reads the real one.
static NSString *LayaSignedAppIDOverride;
/// Tests stand in for whether Laya runs inside another app; nil looks at the process.
static NSNumber *LayaHostedOverride;

static void LayaLoadAssociation(void) {
#ifndef LAYA_NOW_PLAYING_TEST
    static dispatch_once_t once;
    dispatch_once(&once, ^{
        NSDictionary *info = [NSDictionary dictionaryWithContentsOfFile:
            [NSBundle.mainBundle.bundlePath stringByAppendingPathComponent:@"Info.plist"]];
        LayaInstalledBundleID = [info[@"CFBundleIdentifier"] copy];
        // Retain the handle for the process lifetime. Missing SPI is a no-op.
        void *framework = dlopen("/System/Library/PrivateFrameworks/MediaRemote.framework/MediaRemote", RTLD_LAZY | RTLD_LOCAL);
        if (framework) {
            LayaLocalOrigin = dlsym(framework, "MRMediaRemoteGetLocalOrigin");
            LayaSetParent = dlsym(framework, "MRMediaRemoteSetParentApplication");
        }
    });
#endif
}

/// The application-identifier this process was signed with (TEAMID.bundle), as BitChord's NPSignedAppID. The
/// Security calls are not public SDK API, so they are looked up at run time; nil when they or the value are absent.
static NSString *LayaSignedAppID(void) {
    CFTypeRef (*create)(CFAllocatorRef) = dlsym(RTLD_DEFAULT, "SecTaskCreateFromSelf");
    CFTypeRef (*copy)(CFTypeRef, CFStringRef, CFErrorRef *) = dlsym(RTLD_DEFAULT, "SecTaskCopyValueForEntitlement");
    if (!create || !copy) return nil;
    CFTypeRef task = create(kCFAllocatorDefault);
    if (!task) return nil;
    CFTypeRef value = copy(task, CFSTR("application-identifier"), NULL);
    CFRelease(task);
    if (!value) return nil;
    NSString *result = CFGetTypeID(value) == CFStringGetTypeID() ? [(__bridge NSString *)value copy] : nil;
    CFRelease(value);
    return result;
}

/// Whether this process is another app running Laya inside it (LiveContainer): the process's own executable, image 0,
/// lies outside the bundle Laya reports as its main one. An install re-signed under another App ID (a signing service's
/// profile) runs its own executable and is not hosted, whatever its signature says.
static BOOL LayaRunsInsideAnotherApp(void) {
    if (LayaHostedOverride) return LayaHostedOverride.boolValue;
    const char *image = _dyld_get_image_name(0);
    if (!image) return NO;
    NSString *executable = [[NSString stringWithUTF8String:image] stringByResolvingSymlinksInPath];
    NSString *bundle = [NSBundle.mainBundle.bundlePath stringByResolvingSymlinksInPath];
    return bundle.length > 0 && ![executable hasPrefix:[bundle stringByAppendingString:@"/"]];
}

/// The app iOS should open from Now Playing. Normally the installed one. Run inside another app (Laya in
/// LiveContainer: installed com.music.laya, signed TEAMID.com.kdt.livecontainer.TEAMID), iOS has no installed
/// com.music.laya to open, so the host named by the signature is the target, and opening it shows Laya running
/// inside (#27). Only when hosted: an install merely re-signed under another App ID is still the app iOS opens, and
/// naming its signing profile's ID instead broke the tap there. A wildcard App ID names no app either.
static NSString *LayaAssociationTarget(NSString *installed, NSString *signedID, BOOL hosted) {
    if (!installed.length) return nil;
    if (!hosted) return installed;
    NSRange dot = [signedID rangeOfString:@"."];
    if (dot.location == NSNotFound) return installed;
    NSString *host = [signedID substringFromIndex:dot.location + 1];
    if (!host.length || [host containsString:@"*"] || [host isEqualToString:installed]) return installed;
    return host;
}

static NSString *LayaCurrentTarget(void) {
    return LayaAssociationTarget(LayaInstalledBundleID, LayaSignedAppIDOverride ?: LayaSignedAppID(), LayaRunsInsideAnotherApp());
}

void LayaBindNowPlayingApplication(void) {
    LayaLoadAssociation();
    NSString *target = LayaCurrentTarget();
    if (!target.length || !LayaLocalOrigin || !LayaSetParent || LayaAssociationFailed) return;
    @try {
        void *origin = LayaLocalOrigin();
        LayaOriginMissing = origin == NULL;
        if (origin) {
            LayaSetParent(origin, (__bridge CFStringRef)target);
            LayaAssociationRequests++;
        }
    } @catch (NSException *exception) {
        // An OS-specific failure must never interrupt audio or metadata updates.
        LayaAssociationFailed = YES;
    }
}

NSString *LayaNowPlayingDiagnostics(void) {
    LayaLoadAssociation();
    NSString *installed = LayaInstalledBundleID.length ? LayaInstalledBundleID : @"unavailable";
    NSString *signedID = LayaSignedAppIDOverride ?: LayaSignedAppID();
    // Matching is TEAMID.<installed bundle ID>. A mismatch is either a host app running Laya (LiveContainer), which
    // Now Playing then names, or a re-signing under another App ID, which changes nothing (LayaAssociationTarget).
    BOOL hosted = LayaRunsInsideAnotherApp();
    NSString *match = !signedID.length ? @"unknown (signed App ID unavailable)"
        : [signedID hasSuffix:[@"." stringByAppendingString:installed]] ? @"yes"
        : hosted ? @"no (running inside another app, e.g. LiveContainer; Now Playing names that app)"
        : @"no (re-signed under another App ID; Now Playing keeps the installed app)";
    NSString *api = LayaAssociationFailed ? @"failed (exception; off until relaunch)"
        : (LayaLocalOrigin && LayaSetParent) ? @"available" : @"unavailable";
    return [NSString stringWithFormat:
        @"--- Now Playing -> open app (#27) ---\n"
        @"iOS: %@\n"
        @"Installed bundle ID: %@\n"
        @"Signed App ID: %@\n"
        @"Signed App ID matches: %@\n"
        @"Running inside another app: %@\n"
        @"Now Playing opens: %@\n"
        @"MediaRemote association API: %@\n"
        @"Local origin: %@\n"
        @"Association requests sent: %lu (sent is not accepted by iOS)",
        NSProcessInfo.processInfo.operatingSystemVersionString, installed, signedID ?: @"unavailable", match, hosted ? @"yes" : @"no", LayaCurrentTarget() ?: @"nothing (no identity)", api,
        LayaOriginMissing ? @"missing at last request" : @"present", (unsigned long)LayaAssociationRequests];
}
