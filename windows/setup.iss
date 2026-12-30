; The installer: sh build.sh setup. For one user, no administrator. The updater of Mira runs it with /VERYSILENT /UPDATED.
#ifndef Version
  #define Version "0.0.0"
#endif

[Setup]
AppId={{31853A95-1BCF-427F-83A4-1EC591CA0C9E}
AppName=Mira
AppVersion={#Version}
AppVerName=Mira {#Version}
AppPublisher=Akihiro2004
AppPublisherURL=https://github.com/Akihiro2004/mira_companion
VersionInfoVersion={#Version}
VersionInfoDescription=Mira Setup
DefaultDirName={localappdata}\Programs\Mira
PrivilegesRequired=lowest
DisableProgramGroupPage=yes
DisableDirPage=auto
DisableReadyPage=yes
DisableWelcomePage=no
MinVersion=10.0
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
WizardStyle=modern
WizardImageFile=side.png
WizardSmallImageFile=small.png
SetupIconFile=mira.ico
UninstallDisplayIcon={app}\Mira.exe
UninstallDisplayName=Mira
OutputDir=..\build
OutputBaseFilename=Mira-Setup-{#Version}
Compression=lzma2/max
SolidCompression=yes
CloseApplications=no
SetupMutex=Local\Mira-Setup

[Messages]
WizardSelectTasks=Options
SelectTasksDesc=You can change these later.
SelectTasksLabel2=Choose what you would like, then click Next.
WelcomeLabel1=Welcome to Mira
WelcomeLabel2=She lives on your desktop: walks along your windows, eats cookies and keeps you company.%n%nThis installs version {#Version}.
FinishedHeadingLabel=Mira is ready
FinishedLabelNoIcons=Right-click her for everything she can do.
FinishedLabel=Right-click her for everything she can do.

[Tasks]
Name: autostart; Description: "Start Mira with Windows"
Name: desktop; Description: "Desktop shortcut"

[Files]
Source: "..\app\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs; Excludes: "\conf\settings.properties,\conf\*.tsv,\conf\*.log*,\conf\*.lck,*.bak"

[Icons]
Name: "{autoprograms}\Mira"; Filename: "{app}\Mira.exe"; AppUserModelID: "Akihiro2004.Mira"
Name: "{autodesktop}\Mira"; Filename: "{app}\Mira.exe"; AppUserModelID: "Akihiro2004.Mira"; Tasks: desktop

[Registry]
; An update leaves this as the user has it in the settings of Mira
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "Mira"; ValueData: """{app}\Mira.exe"""; Tasks: autostart; Check: not Updating

[Run]
Filename: "{app}\Mira.exe"; Description: "Start Mira"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "{app}\Mira.exe"; Parameters: "--quit"; RunOnceId: "Quit"; Flags: runhidden

[Code]
function Updating: Boolean;
begin
  Result := Pos('/UPDATED', Uppercase(GetCmdTail)) > 0;
end;

{ She says goodbye before her files change. }
function PrepareToInstall(var NeedsRestart: Boolean): String;
var Code: Integer;
begin
  if FileExists(ExpandConstant('{app}\Mira.exe')) then
    if Exec(ExpandConstant('{app}\Mira.exe'), '--quit', '', SW_HIDE, ewWaitUntilTerminated, Code) and (Code = 2) then
      Result := 'Mira is still busy. Please close her from the icon near the clock and try again.';
end;

{ After an update she comes back, also when it did not work: then it is the old one. }
var Done: Boolean;
procedure CurStepChanged(Step: TSetupStep);
begin
  if Step = ssDone then Done := True;
end;
procedure DeinitializeSetup;
var Code: Integer; How: String;
begin
  if not Updating then exit;
  if Done then How := '--updated' else How := '';
  try
    Exec(ExpandConstant('{app}\Mira.exe'), How, '', SW_SHOWNORMAL, ewNoWait, Code);
  except
  end;
end;

{ Settings, diary and cookies stay unless the user wants them gone. }
procedure CurUninstallStepChanged(Step: TUninstallStep);
begin
  if Step <> usPostUninstall then exit;
  RegDeleteValue(HKCU, 'Software\Microsoft\Windows\CurrentVersion\Run', 'Mira');
  if DirExists(ExpandConstant('{userappdata}\Mira')) and not UninstallSilent then
    if MsgBox('Delete her diary, cookies and settings too?', mbConfirmation, MB_YESNO or MB_DEFBUTTON2) = IDYES then
      DelTree(ExpandConstant('{userappdata}\Mira'), True, True, True);
end;
