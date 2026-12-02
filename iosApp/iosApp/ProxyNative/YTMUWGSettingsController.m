#import "YTMUWGSettingsController.h"
#import "YTMUWGCore.h"
#import <objc/message.h>

@interface NSBundle (YTMusicUltimate)
@property (class, nonatomic, readonly) NSBundle *ytmu_defaultBundle;
@end

// Localized string with an English fallback for languages without the key.
#define WGLOC(key, fallback) [NSBundle.ytmu_defaultBundle localizedStringForKey:key value:fallback table:nil]

// Laya's own settings colours (LayaTheme): a black page, #1C1C1E cards, #2C2C2E rules, white controls, so this
// screen reads as one of the app's settings pages rather than a stock UIKit sheet.
static UIColor *WGDynamic(UInt32 dark, UInt32 light) {
    return [UIColor colorWithDynamicProvider:^UIColor *(UITraitCollection *traits) {
        UInt32 rgb = traits.userInterfaceStyle == UIUserInterfaceStyleDark ? dark : light;
        return [UIColor colorWithRed:((rgb >> 16) & 0xFF) / 255.0 green:((rgb >> 8) & 0xFF) / 255.0 blue:(rgb & 0xFF) / 255.0 alpha:1];
    }];
}
static UIColor *WGPageColor(void) { return WGDynamic(0x000000, 0xFFFFFF); }
static UIColor *WGCardColor(void) { return WGDynamic(0x1C1C1E, 0xF2F2F7); }
static UIColor *WGRuleColor(void) { return WGDynamic(0x2C2C2E, 0xE5E5EA); }
static UIColor *WGSecondaryColor(void) { return WGDynamic(0x8E8E93, 0x6E6E73); }
/** Action rows: the app's primary (white on dark), not iOS blue. */
static UIColor *WGActionColor(void) { return UIColor.labelColor; }

typedef NS_ENUM(NSInteger, WGSection) { WGSectionTunnel, WGSectionScope, WGSectionServer, WGSectionProfile, WGSectionChecks, WGSectionAdvanced, WGSectionResult, WGSectionCount };
typedef NS_ENUM(NSInteger, WGCheckRow) { WGCheckCountry, WGCheckConnection, WGCheckScan, WGCheckCopy, WGCheckCount };

@interface YTMUWGSettingsController ()
@property (nonatomic, strong) UISwitch *enabledSwitch;
@property (nonatomic, strong) UISwitch *forceSwitch;
@property (nonatomic, strong) UISwitch *scopeSwitch;
@property (nonatomic, strong) UISegmentedControl *kindControl;
@property (nonatomic, strong) UITextField *hostField, *portField, *userField, *passField;
@property (nonatomic, copy) NSDictionary *profile;
@property (nonatomic, strong) NSMutableDictionary<NSString *, NSString *> *checks;
@property (nonatomic, copy) NSString *resultText;
@property (nonatomic, copy) NSArray<NSString *> *scanLines;
@property (nonatomic, strong) NSURLSession *session;
@property (nonatomic) BOOL busy;
@end

@implementation YTMUWGSettingsController

- (instancetype)init { return [super initWithStyle:UITableViewStyleInsetGrouped]; }

- (void)viewDidLoad {
    [super viewDidLoad];
    self.title = WGLOC(@"WG_TITLE", @"In-app WireGuard / Proxy");
    self.checks = [NSMutableDictionary dictionary];
    self.enabledSwitch = [UISwitch new];
    [self.enabledSwitch addTarget:self action:@selector(toggleEnabled:) forControlEvents:UIControlEventValueChanged];
    self.forceSwitch = [UISwitch new];
    [self.forceSwitch addTarget:self action:@selector(toggleForce:) forControlEvents:UIControlEventValueChanged];
    self.scopeSwitch = [UISwitch new];
    [self.scopeSwitch addTarget:self action:@selector(toggleScope:) forControlEvents:UIControlEventValueChanged];
    self.kindControl = [[UISegmentedControl alloc] initWithItems:@[@"WireGuard", @"HTTP", @"HTTPS", @"SOCKS5"]];
    [self.kindControl addTarget:self action:@selector(kindChanged) forControlEvents:UIControlEventValueChanged];
    NSDictionary *server = YTMUWGSettingExternalProxy();
    self.hostField = [self field:@"proxy.example.com" text:server[@"host"]];
    self.portField = [self field:@"8080" text:server[@"port"]];
    self.portField.keyboardType = UIKeyboardTypeNumberPad;
    self.userField = [self field:WGLOC(@"WG_OPTIONAL", @"optional") text:server[@"username"]];
    self.passField = [self field:YTMUWGHasStoredProxyPassword() ? WGLOC(@"WG_PASSWORD_SAVED", @"saved (leave empty to keep)") : WGLOC(@"WG_OPTIONAL", @"optional") text:nil];
    self.passField.secureTextEntry = YES;
    self.tableView.backgroundColor = WGPageColor();
    self.tableView.sectionHeaderTopPadding = 0;
    self.tableView.estimatedSectionFooterHeight = 40;
    self.tableView.separatorColor = WGRuleColor();
    self.view.tintColor = WGActionColor();
    for (UISwitch *toggle in @[self.enabledSwitch, self.forceSwitch, self.scopeSwitch]) {
        // The app's switch: a white track with a black thumb when on.
        toggle.onTintColor = UIColor.labelColor;
        toggle.thumbTintColor = UIColor.systemBackgroundColor;
    }
    self.kindControl.selectedSegmentTintColor = WGDynamic(0x3A3A3C, 0xFFFFFF);
    self.tableView.keyboardDismissMode = UIScrollViewKeyboardDismissModeOnDrag;
    self.tableView.rowHeight = UITableViewAutomaticDimension;
    self.tableView.estimatedRowHeight = 48;
    [self reloadState];
}

- (UITextField *)field:(NSString *)placeholder text:(NSString *)text {
    UITextField *field = [[UITextField alloc] initWithFrame:CGRectMake(0, 0, 200, 34)];
    field.placeholder = placeholder;
    field.text = text;
    field.textAlignment = NSTextAlignmentRight;
    field.autocapitalizationType = UITextAutocapitalizationTypeNone;
    field.autocorrectionType = UITextAutocorrectionTypeNo;
    field.clearButtonMode = UITextFieldViewModeWhileEditing;
    return field;
}

static NSArray<NSString *> *Kinds(void) { return @[YTMUWGKindWireGuard, YTMUWGKindHTTP, YTMUWGKindHTTPS, YTMUWGKindSOCKS5]; }

- (NSString *)selectedKind { return Kinds()[MAX(0, self.kindControl.selectedSegmentIndex)]; }
- (BOOL)selectedWireGuard { return [self.selectedKind isEqualToString:YTMUWGKindWireGuard]; }

- (void)kindChanged {
    [self.view endEditing:YES];
    [self.tableView reloadData];
}

- (void)reloadState {
    NSUInteger index = [Kinds() indexOfObject:YTMUWGSettingKind()];
    self.kindControl.selectedSegmentIndex = index == NSNotFound ? 0 : (NSInteger)index;
    self.profile = YTMUWGStoredProfileSummary();
    self.enabledSwitch.on = YTMUWGSettingEnabled();
    self.forceSwitch.on = YTMUWGSettingForceNativeStack();
    self.scopeSwitch.on = YTMUWGSettingCatalogOnly();
    [self.tableView reloadData];
}

#pragma mark - Text

- (NSString *)stateLine {
    YTMUWGState state = YTMUWGCurrentState();
    NSString *text;
    switch (state) {
        case YTMUWGStateOff: text = WGLOC(@"WG_STATE_OFF", @"Off in this launch"); break;
        case YTMUWGStateUnsupported: text = WGLOC(@"WG_STATE_UNSUPPORTED", @"Requires iOS 17 or later"); break;
        case YTMUWGStateWaitingProfile: text = WGLOC(@"WG_STATE_WAITING", @"Waiting for Keychain (unlock the device)"); break;
        case YTMUWGStateStarting: text = WGLOC(@"WG_STATE_STARTING", @"Starting"); break;
        case YTMUWGStateRunning: text = WGLOC(@"WG_STATE_RUNNING", @"Running"); break;
        case YTMUWGStateFailed: text = WGLOC(@"WG_STATE_FAILED", @"Failed — app traffic is blocked, not sent directly"); break;
        case YTMUWGStateExternalProxy: text = [NSString stringWithFormat:WGLOC(@"WG_STATE_PROXY", @"%@ proxy applied"), YTMUWGActiveKind().uppercaseString]; break;
        case YTMUWGStateBlocked: text = WGLOC(@"WG_STATE_BLOCKED", @"Settings unusable — app traffic is blocked, not sent directly"); break;
    }
    if (state == YTMUWGStateRunning) {
        NSDictionary *status = YTMUWGEngineStatus();
        long long age = [status[@"handshakeAgeSec"] longLongValue];
        NSString *handshake = age < 0 ? WGLOC(@"WG_HANDSHAKE_NONE", @"no handshake yet")
                                      : [NSString stringWithFormat:WGLOC(@"WG_HANDSHAKE_AGO", @"handshake %lld s ago"), age];
        text = [NSString stringWithFormat:@"%@ · %@", text, handshake];
    }
    BOOL kindChanged = YTMUWGActiveThisLaunch() && (![YTMUWGActiveKind() isEqualToString:YTMUWGSettingKind()] ||
                                                    YTMUWGCatalogOnlyThisLaunch() != YTMUWGSettingCatalogOnly());
    if ((YTMUWGSettingEnabled() != YTMUWGActiveThisLaunch() || kindChanged) && state != YTMUWGStateUnsupported)
        text = [text stringByAppendingFormat:@"\n%@", WGLOC(@"WG_RESTART_NEEDED", @"Restart the app to apply the change")];
    return text;
}

- (NSArray<NSArray<NSString *> *> *)profileRows {
    if (!self.profile) return @[];
    NSDictionary *p = self.profile;
    NSString *extra = [NSString stringWithFormat:@"MTU %@ · Keepalive %@ · PSK %@", p[@"mtu"],
                       [p[@"keepalive"] integerValue] ? p[@"keepalive"] : @"-",
                       [p[@"presharedKey"] boolValue] ? WGLOC(@"WG_YES", @"yes") : WGLOC(@"WG_NO", @"no")];
    NSString *endpoint = p[@"endpoint"] ?: @"-";
    if ([p[@"endpointHostname"] boolValue])
        endpoint = [endpoint stringByAppendingFormat:@"\n%@", WGLOC(@"WG_ENDPOINT_DNS", @"Host name: looked up once by the device's DNS to reach the server")];
    return @[
        @[WGLOC(@"WG_ADDRESS", @"Address"), [p[@"addresses"] componentsJoinedByString:@", "] ?: @"-"],
        @[@"DNS", [[p[@"dns"] componentsJoinedByString:@", "] ?: @"-" stringByAppendingFormat:@"\n%@", WGLOC(@"WG_DNS_TUNNEL", @"Queried through the tunnel")]],
        @[WGLOC(@"WG_ENDPOINT", @"Endpoint"), endpoint],
        @[WGLOC(@"WG_OPTIONS", @"Options"), extra],
    ];
}

#pragma mark - Table

- (NSInteger)numberOfSectionsInTableView:(UITableView *)tableView { return WGSectionCount; }

- (NSInteger)tableView:(UITableView *)tableView numberOfRowsInSection:(NSInteger)section {
    switch (section) {
        case WGSectionTunnel: return 3;
        // The scope (off / lists / everything) is chosen in Settings › Sources & connection, as one choice.
        case WGSectionScope: return 0;
        case WGSectionServer:
            if (!self.selectedWireGuard) return 5; // host, port, user, password, save
            return [YTMUWGSettingKind() isEqualToString:YTMUWGKindWireGuard] ? 0 : 1; // save
        case WGSectionProfile:
            return self.selectedWireGuard ? (NSInteger)self.profileRows.count + 2 + (self.profile ? 1 : 0) : 0;
        case WGSectionChecks: return WGCheckCount;
        case WGSectionAdvanced: return 0;
        case WGSectionResult: return self.resultText.length ? 1 : 0;
    }
    return 0;
}

- (NSString *)tableView:(UITableView *)tableView titleForHeaderInSection:(NSInteger)section {
    if (section == WGSectionAdvanced) return nil;
    switch (section) {
        case WGSectionTunnel: return WGLOC(@"WG_SECTION_TUNNEL", @"Connection");
        case WGSectionScope: return nil;
        case WGSectionServer: return self.selectedWireGuard ? nil : WGLOC(@"WG_SECTION_SERVER", @"Proxy server");
        case WGSectionProfile: return self.selectedWireGuard ? WGLOC(@"WG_SECTION_PROFILE", @"WireGuard profile") : nil;
        case WGSectionChecks: return WGLOC(@"WG_SECTION_CHECKS", @"Checks");
        case WGSectionAdvanced: return WGLOC(@"WG_SECTION_ADVANCED", @"Advanced");
        case WGSectionResult: return self.resultText.length ? WGLOC(@"WG_SECTION_RESULT", @"Result") : nil;
    }
    return nil;
}

- (NSString *)tableView:(UITableView *)tableView titleForFooterInSection:(NSInteger)section {
    if (section == WGSectionAdvanced) return nil;
    switch (section) {
        case WGSectionTunnel:
            return WGLOC(@"WG_FOOTER_TUNNEL", @"No system VPN or network extension is used. Laya's own requests and music streams go through WireGuard inside this app, or through the proxy server you enter. If it fails, requests fail instead of going direct. Music videos and the animated covers inside the app are fetched by the iOS player directly and do not use it. Restart the app after changing this. Requires iOS 17.");
        case WGSectionScope: return nil;
        case WGSectionServer:
            return self.selectedWireGuard ? nil : WGLOC(@"WG_FOOTER_SERVER", @"HTTP and HTTPS use HTTP CONNECT (HTTPS encrypts the connection to the proxy and checks its certificate). Host names are resolved by the proxy server. The password is stored in the Keychain. YTMusicUltimate downloads (FFmpeg) work only with HTTP proxies; with HTTPS or SOCKS5 they are blocked instead of going direct.");
        case WGSectionProfile:
            if (!self.selectedWireGuard) return nil;
            return WGLOC(@"WG_FOOTER_PROFILE", @"Standard WireGuard .conf with one [Peer] and AllowedIPs 0.0.0.0/0. The private key is stored only in this device's Keychain and is never shown or copied into diagnostics.");
        case WGSectionChecks:
            return WGLOC(@"WG_FOOTER_CHECKS", @"A successful country check does not mean music will play. Also test playback, next track and lock-screen playback, then copy the diagnostics right after any playback error.");
        case WGSectionAdvanced:
            return WGLOC(@"WG_FOOTER_ADVANCED", @"For Laya versions not verified yet: force the music loader's networkStackType to 0 (URLSession). Leave off unless the diagnostics show Envoy loader tasks.");
    }
    return nil;
}

- (UITableViewCell *)tableView:(UITableView *)tableView cellForRowAtIndexPath:(NSIndexPath *)indexPath {
    UITableViewCell *cell = [[UITableViewCell alloc] initWithStyle:UITableViewCellStyleSubtitle reuseIdentifier:nil];
    cell.textLabel.numberOfLines = 0;
    cell.detailTextLabel.numberOfLines = 0;
    cell.detailTextLabel.textColor = WGSecondaryColor();
    cell.selectionStyle = UITableViewCellSelectionStyleNone;
    NSInteger row = indexPath.row;

    if (indexPath.section == WGSectionTunnel) {
        if (row == 0) {
            cell.textLabel.text = WGLOC(@"WG_ENABLE", @"Use this connection in the app");
            cell.accessoryView = self.enabledSwitch;
            self.enabledSwitch.enabled = YTMUWGIsSupportedOS();
        } else if (row == 1) {
            CGFloat width = MIN(300, self.view.bounds.size.width - 60);
            self.kindControl.frame = CGRectMake(0, 0, width, 32);
            [cell.contentView addSubview:self.kindControl];
            self.kindControl.translatesAutoresizingMaskIntoConstraints = NO;
            [NSLayoutConstraint activateConstraints:@[
                [self.kindControl.centerXAnchor constraintEqualToAnchor:cell.contentView.centerXAnchor],
                [self.kindControl.topAnchor constraintEqualToAnchor:cell.contentView.topAnchor constant:8],
                [self.kindControl.bottomAnchor constraintEqualToAnchor:cell.contentView.bottomAnchor constant:-8],
                [self.kindControl.leadingAnchor constraintEqualToAnchor:cell.contentView.layoutMarginsGuide.leadingAnchor]]];
        } else {
            cell.textLabel.text = WGLOC(@"WG_STATUS", @"Status");
            cell.detailTextLabel.text = [self stateLine];
        }
    } else if (indexPath.section == WGSectionScope) {
        cell.textLabel.text = WGLOC(@"WG_SCOPE_CATALOG", @"Lists only");
        cell.accessoryView = self.scopeSwitch;
    } else if (indexPath.section == WGSectionServer) {
        if (self.selectedWireGuard || row == 4) {
            cell.textLabel.text = WGLOC(@"WG_SAVE_CONNECTION", @"Save this connection type");
            cell.textLabel.textColor = WGActionColor();
            cell.selectionStyle = UITableViewCellSelectionStyleDefault;
        } else {
            NSArray *labels = @[WGLOC(@"WG_SERVER", @"Server"), WGLOC(@"WG_PORT", @"Port"), WGLOC(@"WG_USERNAME", @"User name"), WGLOC(@"WG_PASSWORD", @"Password")];
            NSArray *fields = @[self.hostField, self.portField, self.userField, self.passField];
            cell.textLabel.text = labels[row];
            UITextField *field = fields[row];
            field.frame = CGRectMake(0, 0, MIN(220, self.view.bounds.size.width - 150), 34);
            cell.accessoryView = field;
        }
    } else if (indexPath.section == WGSectionProfile) {
        NSArray *rows = self.profileRows;
        if (row < (NSInteger)rows.count) {
            cell.textLabel.text = rows[row][0];
            cell.detailTextLabel.text = rows[row][1];
        } else {
            NSInteger action = row - (NSInteger)rows.count;
            NSArray *titles = @[self.profile ? WGLOC(@"WG_REIMPORT_FILE", @"Replace from .conf file") : WGLOC(@"WG_IMPORT_FILE", @"Import .conf file"),
                                WGLOC(@"WG_IMPORT_PASTEBOARD", @"Import from clipboard"),
                                WGLOC(@"WG_DELETE_PROFILE", @"Delete profile")];
            cell.textLabel.text = titles[action];
            cell.textLabel.textColor = action == 2 ? UIColor.systemRedColor : WGActionColor();
            cell.selectionStyle = UITableViewCellSelectionStyleDefault;
        }
    } else if (indexPath.section == WGSectionChecks) {
        NSArray *titles = @[WGLOC(@"WG_CHECK_COUNTRY", @"Check country and exit IP"),
                            WGLOC(@"WG_CHECK_CONNECTION", @"Run connection diagnostics (DNS · HTTPS · 206)"),
                            WGLOC(@"WG_CHECK_SCAN", @"Scan transport classes of this version"),
                            WGLOC(@"WG_CHECK_COPY", @"Copy diagnostics")];
        cell.textLabel.text = titles[row];
        cell.textLabel.textColor = self.busy && row < WGCheckCopy ? UIColor.secondaryLabelColor : WGActionColor();
        cell.selectionStyle = UITableViewCellSelectionStyleDefault;
    } else if (indexPath.section == WGSectionAdvanced) {
        cell.textLabel.text = WGLOC(@"WG_FORCE_STACK", @"Force URLSession music loader (unverified versions)");
        cell.accessoryView = self.forceSwitch;
    } else {
        cell.textLabel.text = self.resultText;
        cell.textLabel.font = [UIFont monospacedSystemFontOfSize:11 weight:UIFontWeightRegular];
    }
    return cell;
}

- (void)tableView:(UITableView *)tableView didSelectRowAtIndexPath:(NSIndexPath *)indexPath {
    [tableView deselectRowAtIndexPath:indexPath animated:YES];
    if (indexPath.section == WGSectionServer && (self.selectedWireGuard || indexPath.row == 4)) {
        [self saveConnection];
    } else if (indexPath.section == WGSectionProfile) {
        NSInteger action = indexPath.row - (NSInteger)self.profileRows.count;
        if (action == 0) [self pickFile];
        else if (action == 1) [self importText:UIPasteboard.generalPasteboard.string fromPasteboard:YES];
        else if (action == 2) [self confirmDelete];
    } else if (indexPath.section == WGSectionChecks) {
        if (indexPath.row == WGCheckCopy) [self copyDiagnostics];
        else if (self.busy) return;
        else if (indexPath.row == WGCheckCountry) [self runCountryCheck];
        else if (indexPath.row == WGCheckConnection) [self runConnectionChecks];
        else if (indexPath.row == WGCheckScan) [self runScan];
    }
}

#pragma mark - Settings actions

- (void)alert:(NSString *)title message:(NSString *)message {
    UIAlertController *alert = [UIAlertController alertControllerWithTitle:title message:message preferredStyle:UIAlertControllerStyleAlert];
    [alert addAction:[UIAlertAction actionWithTitle:WGLOC(@"WG_OK", @"OK") style:UIAlertActionStyleDefault handler:nil]];
    [self presentViewController:alert animated:YES completion:nil];
}

- (void)offerRestart {
    UIAlertController *alert = [UIAlertController alertControllerWithTitle:WGLOC(@"WG_RESTART_TITLE", @"Restart required")
        message:WGLOC(@"WG_RESTART_MESSAGE", @"Fully close and reopen Laya to apply this setting.") preferredStyle:UIAlertControllerStyleAlert];
    [alert addAction:[UIAlertAction actionWithTitle:WGLOC(@"WG_LATER", @"Later") style:UIAlertActionStyleCancel handler:nil]];
    [alert addAction:[UIAlertAction actionWithTitle:WGLOC(@"WG_CLOSE_NOW", @"Close app now") style:UIAlertActionStyleDestructive handler:^(UIAlertAction *action) {
        SEL suspend = NSSelectorFromString(@"suspend");
        if ([UIApplication.sharedApplication respondsToSelector:suspend])
            ((void (*)(id, SEL))objc_msgSend)(UIApplication.sharedApplication, suspend);
        [NSUserDefaults.standardUserDefaults removeObjectForKey:@"LayaProxyLaunchGuard"];
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(0.8 * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{ exit(0); });
    }]];
    [self presentViewController:alert animated:YES completion:nil];
}

- (void)saveConnection {
    [self.view endEditing:YES];
    NSString *password = self.passField.text.length ? self.passField.text : (self.userField.text.length ? nil : @"");
    NSString *reason = nil;
    if (!YTMUWGSaveConnection(self.selectedKind, self.hostField.text, self.portField.text, self.userField.text, password, &reason)) {
        [self alert:WGLOC(@"WG_SAVE_FAILED", @"Could not save") message:reason ?: @""];
        return;
    }
    self.passField.text = nil;
    self.passField.placeholder = YTMUWGHasStoredProxyPassword() ? WGLOC(@"WG_PASSWORD_SAVED", @"saved (leave empty to keep)") : WGLOC(@"WG_OPTIONAL", @"optional");
    [self reloadState];
    if (YTMUWGSettingEnabled() || YTMUWGActiveThisLaunch()) [self offerRestart];
    else [self alert:WGLOC(@"WG_SAVED", @"Saved") message:WGLOC(@"WG_SAVED_ENABLE", @"Turn on \"Use this connection in the app\", then restart the app.")];
}

- (void)toggleEnabled:(UISwitch *)sender {
    if (sender.on && !YTMUWGIsSupportedOS()) {
        sender.on = NO;
        [self alert:WGLOC(@"WG_UNSUPPORTED_TITLE", @"Not supported") message:WGLOC(@"WG_STATE_UNSUPPORTED", @"Requires iOS 17 or later")];
        return;
    }
    BOOL wireguard = [YTMUWGSettingKind() isEqualToString:YTMUWGKindWireGuard];
    if (sender.on && !wireguard && ![YTMUWGSettingExternalProxy()[@"host"] length]) {
        sender.on = NO;
        [self alert:WGLOC(@"WG_NO_SERVER_TITLE", @"No proxy server") message:WGLOC(@"WG_NO_SERVER", @"Enter the proxy server and tap \"Save this connection type\" first.")];
        return;
    }
    if (sender.on && wireguard && !YTMUWGHasProfile()) {
        sender.on = NO;
        [self alert:WGLOC(@"WG_NO_PROFILE_TITLE", @"No profile") message:WGLOC(@"WG_NO_PROFILE", @"Import a WireGuard .conf file first.")];
        return;
    }
    YTMUWGSetSettingEnabled(sender.on);
    [self reloadState];
    [self offerRestart];
}

- (void)toggleScope:(UISwitch *)sender {
    YTMUWGSetSettingCatalogOnly(sender.on);
    [self reloadState];
    if (YTMUWGSettingEnabled()) [self offerRestart];
}

- (void)toggleForce:(UISwitch *)sender {
    YTMUWGSetSettingForceNativeStack(sender.on);
    [self offerRestart];
}

#pragma mark - Profile import

- (void)pickFile {
    // public.data/public.item cover .conf files, which have no registered type.
    // initWithDocumentTypes:inMode: works on every iOS version the tweak supports.
    UIDocumentPickerViewController *picker = [[UIDocumentPickerViewController alloc]
        initWithDocumentTypes:@[@"public.data", @"public.text", @"public.item"] inMode:UIDocumentPickerModeImport];
    picker.delegate = self;
    picker.allowsMultipleSelection = NO;
    [self presentViewController:picker animated:YES completion:nil];
}

- (void)documentPicker:(UIDocumentPickerViewController *)controller didPickDocumentsAtURLs:(NSArray<NSURL *> *)urls {
    NSURL *url = urls.firstObject;
    if (!url) return;
    BOOL scoped = [url startAccessingSecurityScopedResource];
    NSNumber *size = nil;
    [url getResourceValue:&size forKey:NSURLFileSizeKey error:nil];
    NSData *data = size.unsignedLongLongValue <= 65536 ? [NSData dataWithContentsOfURL:url options:0 error:nil] : nil;
    if (scoped) [url stopAccessingSecurityScopedResource];
    // The picker's imported copy lives in this app's tmp/Inbox; remove it so the
    // private key exists only in the Keychain.
    if ([url.path hasPrefix:NSTemporaryDirectory()] || [url.path containsString:@"/tmp/"] || [url.path containsString:@"-Inbox/"])
        [NSFileManager.defaultManager removeItemAtURL:url error:nil];
    NSString *text = data.length ? [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding] : nil;
    [self importText:text fromPasteboard:NO];
}

- (void)importText:(NSString *)text fromPasteboard:(BOOL)fromPasteboard {
    if (!text.length || text.length > 65536) {
        [self alert:WGLOC(@"WG_IMPORT_FAILED", @"Could not import") message:WGLOC(@"WG_IMPORT_HINT", @"Choose a standard WireGuard .conf (including NordVPN; 64 KB or smaller). OpenVPN profiles are not supported.")];
        return;
    }
    NSString *reason = nil;
    if (!YTMUWGImportProfile(text, &reason)) {
        [self alert:WGLOC(@"WG_IMPORT_FAILED", @"Could not import")
            message:[NSString stringWithFormat:@"%@\n\n%@", WGLOC(@"WG_IMPORT_HINT", @"Choose a standard WireGuard .conf (including NordVPN; 64 KB or smaller). OpenVPN profiles are not supported."), reason ?: @""]];
        return;
    }
    // Do not leave the private key on the clipboard. Only touch the pasteboard
    // when the profile came from it (reading it would otherwise prompt).
    if (fromPasteboard) UIPasteboard.generalPasteboard.string = @"";
    [self reloadState];
    if (!YTMUWGSettingEnabled() && YTMUWGIsSupportedOS() && [YTMUWGSettingKind() isEqualToString:YTMUWGKindWireGuard]) {
        YTMUWGSetSettingEnabled(YES);
        [self reloadState];
    }
    [self offerRestart];
}

- (void)confirmDelete {
    UIAlertController *alert = [UIAlertController alertControllerWithTitle:WGLOC(@"WG_DELETE_PROFILE", @"Delete profile")
        message:WGLOC(@"WG_DELETE_MESSAGE", @"The profile is removed from the Keychain and the tunnel is turned off after restart.") preferredStyle:UIAlertControllerStyleAlert];
    [alert addAction:[UIAlertAction actionWithTitle:WGLOC(@"WG_CANCEL", @"Cancel") style:UIAlertActionStyleCancel handler:nil]];
    [alert addAction:[UIAlertAction actionWithTitle:WGLOC(@"WG_DELETE", @"Delete") style:UIAlertActionStyleDestructive handler:^(UIAlertAction *action) {
        NSString *reason = nil;
        if (!YTMUWGDeleteProfile(&reason)) [self alert:WGLOC(@"WG_DELETE_FAILED", @"Could not delete") message:reason ?: @""];
        [self reloadState];
        [self offerRestart];
    }]];
    [self presentViewController:alert animated:YES completion:nil];
}

#pragma mark - Checks

- (void)setBusy:(BOOL)busy text:(NSString *)text {
    self.busy = busy;
    if (text) self.resultText = text;
    [self.tableView reloadData];
}

- (BOOL)requireActive {
    if (YTMUWGActiveThisLaunch()) return YES;
    [self alert:WGLOC(@"WG_NOT_ACTIVE_TITLE", @"Tunnel is not active")
        message:WGLOC(@"WG_NOT_ACTIVE", @"Turn it on, then fully close and reopen the app. Turn off any system VPN before checking.")];
    return NO;
}

- (void)fetch:(NSString *)urlString range:(NSString *)range completion:(void (^)(NSHTTPURLResponse *response, NSData *data, NSError *error, NSTimeInterval seconds))completion {
    if (!self.session) self.session = YTMUWGTunnelSession(nil);
    NSMutableURLRequest *request = [NSMutableURLRequest requestWithURL:[NSURL URLWithString:urlString]];
    if (range) [request setValue:range forHTTPHeaderField:@"Range"];
    NSDate *start = [NSDate date];
    [[self.session dataTaskWithRequest:request completionHandler:^(NSData *data, NSURLResponse *response, NSError *error) {
        NSTimeInterval seconds = -start.timeIntervalSinceNow;
        dispatch_async(dispatch_get_main_queue(), ^{
            completion([response isKindOfClass:NSHTTPURLResponse.class] ? (NSHTTPURLResponse *)response : nil, data, error, seconds);
        });
    }] resume];
}

static NSString *ErrorText(NSError *error) {
    return error ? [NSString stringWithFormat:@"%@ %ld", error.domain, (long)error.code] : @"";
}

- (void)runCountryCheck {
    if (![self requireActive]) return;
    [self setBusy:YES text:WGLOC(@"WG_CHECKING", @"Checking through the tunnel…")];
    [self fetch:@"https://www.cloudflare.com/cdn-cgi/trace" range:nil completion:^(NSHTTPURLResponse *response, NSData *data, NSError *error, NSTimeInterval seconds) {
        NSString *ip = nil, *loc = nil;
        NSString *body = data ? [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding] : nil;
        for (NSString *line in [body componentsSeparatedByString:@"\n"]) {
            if ([line hasPrefix:@"ip="]) ip = [line substringFromIndex:3];
            if ([line hasPrefix:@"loc="]) loc = [line substringFromIndex:4];
        }
        NSString *text;
        if (error || response.statusCode != 200 || !ip.length || !loc.length) {
            text = [NSString stringWithFormat:@"%@\n%@ HTTP %ld", WGLOC(@"WG_COUNTRY_FAILED", @"Country check failed."), ErrorText(error), (long)response.statusCode];
            self.checks[@"country"] = [NSString stringWithFormat:@"failed %@ HTTP %ld", ErrorText(error), (long)response.statusCode];
        } else {
            text = [NSString stringWithFormat:WGLOC(@"WG_COUNTRY_RESULT", @"Country: %@\nExit IP: %@\n\nThis only proves the tunnel works. Now play a song, skip to the next one and try lock-screen playback."), loc, ip];
            self.checks[@"country"] = [NSString stringWithFormat:@"%@ exit %@ (%.1f s)", loc, ip, seconds];
        }
        [self setBusy:NO text:text];
    }];
}

- (void)runConnectionChecks {
    if (![self requireActive]) return;
    [self setBusy:YES text:WGLOC(@"WG_CHECKING", @"Checking through the tunnel…")];
    NSMutableArray<NSString *> *lines = [NSMutableArray array];
    if (![YTMUWGActiveKind() isEqualToString:YTMUWGKindWireGuard]) {
        // External proxy: URLSession sends host names to the proxy (CONNECT / SOCKS5).
        [lines addObject:WGLOC(@"WG_DNS_BY_PROXY", @"DNS: resolved by the proxy server")];
        self.checks[@"dns"] = @"resolved by external proxy";
        [self checkHTTPS:lines];
        return;
    }
    // Lookups use the profile's DNS servers through the tunnel (Go netstack).
    NSArray<NSString *> *hosts = @[@"music.youtube.com", @"youtubei.googleapis.com", @"redirector.googlevideo.com"];
    __block NSUInteger pending = hosts.count;
    for (NSString *host in hosts) {
        YTMUWGLookupInTunnel(host, ^(NSDictionary *result) {
            BOOL ok = [result[@"ok"] boolValue];
            [lines addObject:ok ? [NSString stringWithFormat:@"DNS (tunnel) %@: OK %@ addr, %@ ms", host, result[@"count"], result[@"ms"]]
                                : [NSString stringWithFormat:@"DNS (tunnel) %@: FAIL %@", host, result[@"error"] ?: @"failed"]];
            self.checks[[@"dns." stringByAppendingString:host]] = ok ? [NSString stringWithFormat:@"ok %@ addr %@ ms", result[@"count"], result[@"ms"]]
                                                                      : [NSString stringWithFormat:@"failed %@", result[@"error"]];
            if (--pending == 0) [self checkHTTPS:lines];
        });
    }
}

- (void)checkHTTPS:(NSMutableArray<NSString *> *)lines {
    [self fetch:@"https://www.google.com/generate_204" range:nil completion:^(NSHTTPURLResponse *response, NSData *data, NSError *error, NSTimeInterval seconds) {
        BOOL ok = !error && response.statusCode == 204;
        [lines addObject:[NSString stringWithFormat:@"HTTPS www.google.com: %@ HTTP %ld %@ (%.1f s)", ok ? @"OK" : @"FAIL", (long)response.statusCode, ErrorText(error), seconds]];
        self.checks[@"https.generate_204"] = [NSString stringWithFormat:@"HTTP %ld %@ %.1fs", (long)response.statusCode, ErrorText(error), seconds];
        [self checkRange:@[@"https://www.gstatic.com/images/branding/googlelogo/2x/googlelogo_color_272x92dp.png",
                           @"https://raw.githubusercontent.com/dayanch96/YTMusicUltimate/main/LICENSE"] index:0 lines:lines];
    }];
}

// A byte-range request like the music loader's. A server that ignores Range
// (HTTP 200) is not counted as success; the next candidate is tried.
- (void)checkRange:(NSArray<NSString *> *)candidates index:(NSUInteger)index lines:(NSMutableArray<NSString *> *)lines {
    if (index >= candidates.count) {
        [lines addObject:@"HTTP 206: FAIL no candidate returned partial content"];
        self.checks[@"range206"] = @"no candidate returned 206";
        [self finishChecks:lines];
        return;
    }
    [self fetch:candidates[index] range:@"bytes=0-1023" completion:^(NSHTTPURLResponse *response, NSData *data, NSError *error, NSTimeInterval seconds) {
        NSString *contentRange = response.allHeaderFields[@"Content-Range"];
        NSString *host = [NSURL URLWithString:candidates[index]].host;
        if (!error && response.statusCode == 206 && data.length == 1024 && [contentRange hasPrefix:@"bytes 0-1023/"]) {
            [lines addObject:[NSString stringWithFormat:@"HTTP 206: OK %@ (%lu B, %.1f s)", host, (unsigned long)data.length, seconds]];
            self.checks[@"range206"] = [NSString stringWithFormat:@"206 ok host=%@ %.1fs", host, seconds];
            [self finishChecks:lines];
        } else {
            [lines addObject:[NSString stringWithFormat:@"HTTP 206: %@ HTTP %ld %@", host, (long)response.statusCode, ErrorText(error)]];
            [self checkRange:candidates index:index + 1 lines:lines];
        }
    }];
}

- (void)finishChecks:(NSMutableArray<NSString *> *)lines {
    [lines addObject:@""];
    [lines addObject:WGLOC(@"WG_CHECKS_NOTE", @"These checks do not prove music playback. Test real playback too.")];
    [self setBusy:NO text:[lines componentsJoinedByString:@"\n"]];
}

- (void)runScan {
    [self setBusy:YES text:WGLOC(@"WG_SCANNING", @"Scanning…")];
    dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
        NSArray *lines = YTMUWGScanTransportClasses();
        dispatch_async(dispatch_get_main_queue(), ^{
            self.scanLines = lines;
            [self setBusy:NO text:[lines componentsJoinedByString:@"\n\n"]];
        });
    });
}

- (void)copyDiagnostics {
    NSString *report = YTMUWGDiagnosticsReport(self.checks);
    if (self.scanLines.count)
        report = [report stringByAppendingFormat:@"\n%@", YTMUWGRedactText([self.scanLines componentsJoinedByString:@"\n"])];
    UIPasteboard.generalPasteboard.string = report;
    self.resultText = report;
    [self.tableView reloadData];
    [self alert:WGLOC(@"WG_COPIED_TITLE", @"Diagnostics copied")
        message:WGLOC(@"WG_COPIED", @"Only counters, HTTP status codes and error codes were copied. Keys, tokens, song URLs and full IP addresses are removed.")];
}

- (void)tableView:(UITableView *)tableView willDisplayCell:(UITableViewCell *)cell forRowAtIndexPath:(NSIndexPath *)indexPath {
    cell.backgroundColor = WGCardColor();
    // Laya's rows: 17 pt titles, 15 pt grey subtitles (the result's monospaced text keeps its own size).
    if (indexPath.section != WGSectionResult) {
        cell.textLabel.font = [UIFont systemFontOfSize:17];
        cell.detailTextLabel.font = [UIFont systemFontOfSize:15];
    }
}

/// A section with no rows (the scope, now chosen in Settings; Advanced; the server rows under WireGuard) still left
/// its header and footer gap, which showed as stretches of empty page between the cards.
- (BOOL)wg_isEmptySection:(NSInteger)section {
    return [self tableView:self.tableView numberOfRowsInSection:section] == 0;
}

- (CGFloat)tableView:(UITableView *)tableView heightForHeaderInSection:(NSInteger)section {
    if ([self wg_isEmptySection:section]) return CGFLOAT_MIN;
    // Laya's group header: 26 pt above the label, 8 below it.
    return [self tableView:tableView titleForHeaderInSection:section].length ? 46 : 18;
}

- (CGFloat)tableView:(UITableView *)tableView heightForFooterInSection:(NSInteger)section {
    if ([self wg_isEmptySection:section]) return CGFLOAT_MIN;
    return [self tableView:tableView titleForFooterInSection:section].length ? UITableViewAutomaticDimension : 8;
}

- (void)tableView:(UITableView *)tableView willDisplayHeaderView:(UIView *)view forSection:(NSInteger)section {
    // As the app's group headers: small, grey, upper case.
    if (![view isKindOfClass:UITableViewHeaderFooterView.class]) return;
    UITableViewHeaderFooterView *header = (UITableViewHeaderFooterView *)view;
    UIListContentConfiguration *content = (UIListContentConfiguration *)header.contentConfiguration;
    if ([content isKindOfClass:UIListContentConfiguration.class] && content.text.length) {
        content.text = content.text.uppercaseString;
        content.textProperties.font = [UIFont systemFontOfSize:13 weight:UIFontWeightMedium];
        content.textProperties.color = WGSecondaryColor();
        header.contentConfiguration = content;
    } else {
        header.textLabel.text = header.textLabel.text.uppercaseString;
        header.textLabel.font = [UIFont systemFontOfSize:13 weight:UIFontWeightMedium];
        header.textLabel.textColor = WGSecondaryColor();
    }
}

- (void)tableView:(UITableView *)tableView willDisplayFooterView:(UIView *)view forSection:(NSInteger)section {
    if (![view isKindOfClass:UITableViewHeaderFooterView.class]) return;
    UITableViewHeaderFooterView *footer = (UITableViewHeaderFooterView *)view;
    UIListContentConfiguration *content = (UIListContentConfiguration *)footer.contentConfiguration;
    if ([content isKindOfClass:UIListContentConfiguration.class] && content.text.length) {
        content.textProperties.color = WGSecondaryColor();
        footer.contentConfiguration = content;
    } else {
        footer.textLabel.textColor = WGSecondaryColor();
    }
}

@end
