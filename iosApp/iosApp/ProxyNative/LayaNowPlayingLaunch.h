#import <Foundation/Foundation.h>

/// Associate system Now Playing with this installed app, including renamed/re-signed builds.
FOUNDATION_EXPORT void LayaBindNowPlayingApplication(void);

/// What the association knows, for Copy log (#27): the installed and signed identities, whether the SPI exists,
/// and how many requests were sent. A request sent is not iOS agreeing to it.
FOUNDATION_EXPORT NSString *LayaNowPlayingDiagnostics(void);
