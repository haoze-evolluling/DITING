; 谛听 (DITING) Windows 安装包 —— Inno Setup 7
;
; 安装行为与旧 NSIS 版保持一致：管理员权限、安装到 Program Files、注册并启动
; DitingDNSService 系统服务、在公共桌面创建“管理页”快捷方式、卸载时可选删除
; %ProgramData%\DITING。覆盖安装旧 NSIS 版本时复用原目录并清理旧卸载项。
;
; 构建方式：desktop\build_exe.bat 或 python toolbox\core\build_manager.py -t exe
; 版本号与 diting-service.exe 路径由 build_manager.py 通过 ISCC --define= 注入，
; 本文件不保存版本字面量。

#ifndef AppVersion
  #error "缺少 AppVersion：请通过 build_manager.py 构建（版本号取自 desktop/service/VERSION）"
#endif

#ifndef AppVersion4
  #error "缺少 AppVersion4：请通过 build_manager.py 构建"
#endif

#ifndef ServiceBinary
  #error "缺少 ServiceBinary：请通过 build_manager.py 构建"
#endif

#define ProductName "谛听 DNS"
#define ProductNameEn "DITING DNS"
#define CompanyName "Diting"
#define ServiceName "DitingDNSService"
#define LegacyUninstallKey "Software\Microsoft\Windows\CurrentVersion\Uninstall\DitingDNS"
#define LegacyProductName "谛听 DNS"
#define WebPort 15353

[Setup]
AppId={{9C4E3B0A-7D2F-4E8A-B1C6-5F0D2A9E3B74}
AppName={#ProductName}
AppVersion={#AppVersion}
AppVerName={#ProductName} {#AppVersion}
AppPublisher={#CompanyName}
DefaultDirName={code:GetDefaultDir}
DefaultGroupName={#ProductName}
DisableProgramGroupPage=yes
DisableDirPage=auto
DisableReadyPage=yes
DisableWelcomePage=no
AllowNoIcons=yes
PrivilegesRequired=admin
PrivilegesRequiredOverridesAllowed=
UsePreviousAppDir=yes
UsePreviousTasks=yes
UsePreviousLanguage=no
OutputDir=.
OutputBaseFilename=setup
SetupIconFile=..\icon.ico
UninstallDisplayIcon={app}\diting-service.exe
UninstallDisplayName={#ProductName}
Compression=lzma2/max
SolidCompression=yes
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
CloseApplications=no
RestartApplications=no
SetupMutex=DitingDNSSetupMutex
WizardStyle=modern dynamic windows11 includetitlebar
WizardImageFile=assets\wizard-light.png
WizardImageFileDynamicDark=assets\wizard.png
WizardSmallImageFile=assets\wizard-small.png
ShowLanguageDialog=no
LanguageDetectionMethod=uilanguage
VersionInfoVersion={#AppVersion4}
VersionInfoCompany={#CompanyName}
VersionInfoDescription={#ProductNameEn} Setup
VersionInfoProductName={#ProductName}
VersionInfoCopyright=Copyright (C) 2026 DITING

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"
Name: "chinesesimplified"; MessagesFile: "compiler:Languages\ChineseSimplified.isl"

[CustomMessages]
english.WelcomeText={#ProductNameEn} runs a privileged local service that accelerates and protects DNS resolution on this PC.%n%nThis will install {#ProductName} {#AppVersion}. Administrator rights are required to register the system service.
chinesesimplified.WelcomeText={#ProductName}通过在本机运行特权系统服务来加速并守护 DNS 解析。%n%n本次将安装{#ProductName} {#AppVersion}；注册系统服务需要管理员权限。
english.ServiceInstallStatus=Registering the {#ProductNameEn} service...
chinesesimplified.ServiceInstallStatus=正在注册{#ProductName}服务...
english.ServiceStartStatus=Starting the {#ProductNameEn} service...
chinesesimplified.ServiceStartStatus=正在启动{#ProductName}服务...
english.UninstallDeleteConfigPrompt=Uninstall will stop and remove the {#ProductNameEn} service, then restore the system DNS settings.%n%nDelete the local configuration and runtime data in the DITING folder under ProgramData as well?%n%nChoose Yes to delete them, or No to keep them for a future reinstall.
chinesesimplified.UninstallDeleteConfigPrompt=卸载将停止并注销{#ProductName}服务，然后还原系统 DNS 设置。%n%n是否同时删除 ProgramData 下 DITING 文件夹中的本地配置与运行数据？%n%n选择“是”将一并删除；选择“否”则保留数据，便于日后重新安装。
english.UninstallRestoreStatus=Stopping the service and restoring system DNS settings...
chinesesimplified.UninstallRestoreStatus=正在停止服务并还原系统 DNS 设置...
english.CleanDataStatus=Removing local configuration and runtime data...
chinesesimplified.CleanDataStatus=正在清理本地配置与运行数据...
english.KeepDataStatus=Keeping local configuration and runtime data.
chinesesimplified.KeepDataStatus=已保留本地配置与运行数据。

[Files]
Source: "{#ServiceBinary}"; DestDir: "{app}"; DestName: "diting-service.exe"; Flags: ignoreversion

[InstallDelete]
; 覆盖旧 NSIS 版或旧 Flutter 桌面端时清理遗留文件与快捷方式。
Type: files; Name: "{app}\uninstall.exe"
Type: files; Name: "{app}\diting_desktop.exe"
Type: files; Name: "{app}\flutter_windows.dll"
Type: filesandordirs; Name: "{app}\data"
Type: files; Name: "{commonprograms}\{#LegacyProductName}.lnk"
Type: files; Name: "{commondesktop}\{#LegacyProductName}.lnk"

[Icons]
; 与旧版一致：公共桌面快捷方式用默认浏览器打开服务内嵌的 Web 管理页。
Name: "{commondesktop}\{#ProductName} 管理页"; Filename: "http://127.0.0.1:{#WebPort}/"; IconFilename: "{app}\diting-service.exe"

[Run]
Filename: "{app}\diting-service.exe"; Parameters: "-service install"; StatusMsg: "{cm:ServiceInstallStatus}"; Flags: runhidden waituntilterminated
Filename: "{sys}\sc.exe"; Parameters: "config {#ServiceName} start= auto"; Flags: runhidden waituntilterminated
Filename: "{app}\diting-service.exe"; Parameters: "-service start"; StatusMsg: "{cm:ServiceStartStatus}"; Flags: runhidden waituntilterminated
Filename: "{sys}\net.exe"; Parameters: "start {#ServiceName}"; Flags: runhidden waituntilterminated

[UninstallDelete]
; 程序目录整体清理，兼容旧版遗留文件；用户数据由 [Code] 按卸载时的选择处理。
Type: filesandordirs; Name: "{app}"

[Code]
const
  ServiceName = 'DitingDNSService';
  LegacyUninstallKey = 'Software\Microsoft\Windows\CurrentVersion\Uninstall\DitingDNS';
  RunKey = 'Software\Microsoft\Windows\CurrentVersion\Run';
  RunValue = 'DitingDNS';

var
  DeleteConfig: Boolean;

function GetLegacyInstallDir: String;
var
  UninstallString: String;
begin
  Result := '';
  if RegQueryStringValue(HKLM64, LegacyUninstallKey, 'UninstallString', UninstallString) then
  begin
    UninstallString := RemoveQuotes(UninstallString);
    if UninstallString <> '' then
      Result := ExtractFileDir(UninstallString);
  end;
end;

function GetDefaultDir(Param: String): String;
var
  Dir: String;
begin
  { 旧 NSIS 版可能安装在默认目录之外，优先沿用其安装位置。 }
  Dir := GetLegacyInstallDir;
  if (Dir <> '') and DirExists(Dir) then
    Result := Dir
  else
    Result := ExpandConstant('{autopf}\Diting\{#ProductName}');
end;

procedure StopService;
var
  ResultCode: Integer;
  Exe: String;
begin
  Exe := ExpandConstant('{app}\diting-service.exe');
  { 先让服务优雅停止（自动还原 DNS 接管），再通过 SCM 与进程兜底。 }
  if FileExists(Exe) then
    Exec(Exe, '-service stop', '', SW_HIDE, ewWaitUntilTerminated, ResultCode);
  Exec(ExpandConstant('{sys}\net.exe'), 'stop ' + ServiceName, '',
    SW_HIDE, ewWaitUntilTerminated, ResultCode);
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/IM diting-service.exe /F /T', '',
    SW_HIDE, ewWaitUntilTerminated, ResultCode);
  Sleep(800);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  { 覆盖升级时先停止旧服务，避免 diting-service.exe 被占用导致复制失败。 }
  StopService;
  Result := '';
end;

procedure CloseLegacyEntries;
begin
  if RegKeyExists(HKLM64, LegacyUninstallKey) then
  begin
    RegDeleteKeyIncludingSubkeys(HKLM64, LegacyUninstallKey);
    Log('Removed legacy NSIS uninstall entry');
  end;
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if CurStep = ssPostInstall then
    CloseLegacyEntries;
end;

procedure InitializeWizard;
var
  Gap: Integer;
begin
  WizardForm.WelcomeLabel2.Caption := ExpandConstant('{cm:WelcomeText}');
  { 复用 Next/Cancel 之间的间距，保持 Back/Next 按钮对对齐。 }
  Gap := WizardForm.CancelButton.Left - WizardForm.NextButton.Left -
    WizardForm.NextButton.Width;
  WizardForm.BackButton.Left :=
    WizardForm.NextButton.Left - WizardForm.BackButton.Width - Gap;
end;

function HasUninstallParam(const Name: String): Boolean;
var
  I: Integer;
begin
  Result := False;
  for I := 1 to ParamCount do
    if CompareText(ParamStr(I), Name) = 0 then
    begin
      Result := True;
      Exit;
    end;
end;

function InitializeUninstall: Boolean;
begin
  Result := True;
  { 默认与旧 NSIS 版一致：删除本地配置。/KEEPCONFIG、/DELETECONFIG 可跳过询问。 }
  if HasUninstallParam('/KEEPCONFIG') or HasUninstallParam('-KEEPCONFIG') or
     HasUninstallParam('--KEEPCONFIG') then
    DeleteConfig := False
  else if HasUninstallParam('/DELETECONFIG') or HasUninstallParam('-DELETECONFIG') or
          HasUninstallParam('--DELETECONFIG') then
    DeleteConfig := True
  else if UninstallSilent then
    DeleteConfig := True
  else
    DeleteConfig := MsgBox(ExpandConstant('{cm:UninstallDeleteConfigPrompt}'),
      mbConfirmation, MB_YESNO) = IDYES;
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  Exe: String;
  RestoreBat: String;
  ResultCode: Integer;
begin
  if CurUninstallStep <> usUninstall then
    exit;

  if not UninstallSilent then
    UninstallProgressForm.StatusLabel.Caption := ExpandConstant('{cm:UninstallRestoreStatus}');

  Exe := ExpandConstant('{app}\diting-service.exe');

  { 停止服务并还原系统网络 DNS 接管状态。 }
  if FileExists(Exe) then
    Exec(Exe, '-service stop', '', SW_HIDE, ewWaitUntilTerminated, ResultCode);
  Exec(ExpandConstant('{sys}\net.exe'), 'stop ' + ServiceName, '',
    SW_HIDE, ewWaitUntilTerminated, ResultCode);
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/IM diting-service.exe /F /T', '',
    SW_HIDE, ewWaitUntilTerminated, ResultCode);

  RestoreBat := ExpandConstant('{commonappdata}\DITING\restore-dns.bat');
  if FileExists(RestoreBat) then
    { 应急脚本结尾的 pause（以及非管理员分支里的 pause）会等待按键，
      而卸载时它以隐藏窗口运行、无人可按键，必须把标准输入重定向到 nul，
      否则卸载会永久卡在“正在卸载”。 }
    Exec(ExpandConstant('{sys}\cmd.exe'), '/c ""' + RestoreBat + '"" <nul', '',
      SW_HIDE, ewWaitUntilTerminated, ResultCode);
  if FileExists(Exe) then
    Exec(Exe, '-restore', '', SW_HIDE, ewWaitUntilTerminated, ResultCode);
  Exec(ExpandConstant('{sys}\ipconfig.exe'), '/flushdns', '',
    SW_HIDE, ewWaitUntilTerminated, ResultCode);

  { 从系统服务管理器中注销服务。 }
  if FileExists(Exe) then
    Exec(Exe, '-service uninstall', '', SW_HIDE, ewWaitUntilTerminated, ResultCode);
  Exec(ExpandConstant('{sys}\sc.exe'), 'delete ' + ServiceName, '',
    SW_HIDE, ewWaitUntilTerminated, ResultCode);

  if DeleteConfig then
  begin
    if not UninstallSilent then
      UninstallProgressForm.StatusLabel.Caption := ExpandConstant('{cm:CleanDataStatus}');
    DelTree(ExpandConstant('{commonappdata}\DITING'), True, True, True);
  end
  else
    Log(ExpandConstant('{cm:KeepDataStatus}'));

  RegDeleteValue(HKCU, RunKey, RunValue);
end;
