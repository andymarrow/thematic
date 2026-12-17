; Floofs for Windows: the installer (Inno Setup 6), built on GitHub's Windows machines by .github/workflows/windows.yml:
;   iscc /DAppVer=1.0.0 desktop\installer\windows\Floofs.iss
; For this person only: no administrator, nothing to choose. Floofs lands in %LOCALAPPDATA%\Programs\Floofs with a
; Start menu entry and floofs:// links (the way back from signing in and paying), and opens when it's done. An update
; stops the Floofs that's running first; removing Floofs keeps its settings.

#ifndef AppVer
  #define AppVer "1.0.0"
#endif

[Setup]
; never change: it's how Windows knows an update is Floofs
AppId={{CDE87443-5153-4085-B28B-E6103FFF1C41}
AppName=Floofs
AppVersion={#AppVer}
AppVerName=Floofs
AppPublisher=Floofs
AppPublisherURL=https://floofs-world.miheretab.space
AppSupportURL=https://floofs-world.miheretab.space
VersionInfoVersion={#AppVer}
VersionInfoProductName=Floofs
VersionInfoDescription=Floofs installer
PrivilegesRequired=lowest
DefaultDirName={autopf}\Floofs
DisableDirPage=yes
DisableProgramGroupPage=yes
DisableReadyPage=yes
DisableWelcomePage=yes
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.17763
WizardStyle=modern
WizardImageFile=art\wizard-164.bmp,art\wizard-328.bmp
WizardSmallImageFile=art\small-55.bmp,art\small-110.bmp
SetupIconFile=..\..\icon\Floofs.ico
UninstallDisplayIcon={app}\Floofs.exe
UninstallDisplayName=Floofs
OutputDir=..\..\build\installer
OutputBaseFilename=Floofs-Setup
Compression=lzma2/max
SolidCompression=yes
ShowLanguageDialog=no
CloseApplications=no

[Languages]
Name: "en"; MessagesFile: "compiler:Default.isl"

[Messages]
FinishedHeadingLabel=Floofs is ready
FinishedLabelNoIcons=Your floofs are on their way to your taskbar.
FinishedLabel=Your floofs are on their way to your taskbar.
ClickFinish=

[InstallDelete]
; an update replaces the app and its Java, so nothing old is left behind
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "..\..\build\compose\binaries\main\app\Floofs\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\Floofs"; Filename: "{app}\Floofs.exe"

[Registry]
; floofs:// links open Floofs (Floofs also keeps these up to date itself on every start)
Root: HKA; Subkey: "Software\Classes\floofs"; ValueType: string; ValueData: "URL:Floofs"; Flags: uninsdeletekey
Root: HKA; Subkey: "Software\Classes\floofs"; ValueType: string; ValueName: "URL Protocol"; ValueData: ""
Root: HKA; Subkey: "Software\Classes\floofs\DefaultIcon"; ValueType: string; ValueData: """{app}\Floofs.exe"",0"
Root: HKA; Subkey: "Software\Classes\floofs\shell\open\command"; ValueType: string; ValueData: """{app}\Floofs.exe"" ""%1"""
; "Open when I sign in" is switched on from Floofs' menu; removing Floofs switches it off
Root: HKA; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: none; ValueName: "Floofs"; Flags: uninsdeletevalue
Root: HKA; Subkey: "Software\Microsoft\Windows\CurrentVersion\Explorer\StartupApproved\Run"; ValueType: none; ValueName: "Floofs"; Flags: uninsdeletevalue

[Run]
Filename: "{app}\Floofs.exe"; Description: "Open Floofs"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "{sys}\taskkill.exe"; Parameters: "/f /im Floofs.exe"; Flags: runhidden; RunOnceId: "StopFloofs"

[Code]
// An update: stop the Floofs that's running, so its files can be replaced (it saves as it goes, nothing is lost).
function PrepareToInstall(var NeedsRestart: Boolean): String;
var
  Code: Integer;
begin
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/f /im Floofs.exe', '', SW_HIDE, ewWaitUntilTerminated, Code);
  Sleep(600);
  Result := '';
end;
