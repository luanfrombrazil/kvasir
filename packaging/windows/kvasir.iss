; Instalador do Kvasir para Windows (Inno Setup 6 ou 7).
; O empacotar.ps1 passa AppVersion (só os números), AppFullVersion (com o rótulo de uma
; pré-versão, como 0.1-alpha), AppImage (a pasta que o jpackage gerou) e OutputDir.

#ifndef AppVersion
  #define AppVersion "0.1"
#endif
#ifndef AppFullVersion
  #define AppFullVersion AppVersion
#endif
#ifndef AppImage
  #define AppImage "..\..\target\dist\Kvasir"
#endif
#ifndef OutputDir
  #define OutputDir "..\..\target\dist"
#endif

[Setup]
AppId={{6F1C2B7E-3D1A-4F5E-9A3B-2C7D8E9F0A14}
AppName=Kvasir
AppVersion={#AppVersion}
AppVerName=Kvasir {#AppFullVersion}
AppPublisher=Kvasir
DefaultDirName={autopf}\Kvasir
DefaultGroupName=Kvasir
DisableProgramGroupPage=yes
; Só para mim ou para todos os usuários: o instalador pergunta no começo.
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
SetupIconFile=..\icon\kvasir.ico
UninstallDisplayIcon={app}\Kvasir.exe
OutputDir={#OutputDir}
OutputBaseFilename=Kvasir-{#AppFullVersion}
Compression=lzma2
SolidCompression=yes
WizardStyle=modern

[Languages]
Name: "pt"; MessagesFile: "compiler:Languages\BrazilianPortuguese.isl"

[CustomMessages]
pt.InstallTectonic=Instalar o Tectonic (para compilar as notas em LaTeX)
pt.InstallGit=Instalar o Git (para as Versões das trilhas)

[Files]
Source: "{#AppImage}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "extras.ps1"; DestDir: "{app}\installer"; Flags: ignoreversion

[Icons]
Name: "{autoprograms}\Kvasir"; Filename: "{app}\Kvasir.exe"
Name: "{autodesktop}\Kvasir"; Filename: "{app}\Kvasir.exe"

[Run]
; As caixinhas do fim, como as do DirectX e do VC++ nos jogos. Cada uma só aparece quando o
; programa ainda não está no computador.
; O Inno Setup roda o que tem postinstall como o usuário que abriu o instalador, sem a elevação
; da instalação para todos; runascurrentuser mantém a elevação, sem a qual o PowerShell não
; grava em {app}\tools (em Arquivos de Programas) nem instala o Git para todos.
Filename: "powershell.exe"; \
  Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\installer\extras.ps1"" -Program tectonic -AppDir ""{app}"""; \
  Description: "{cm:InstallTectonic}"; Flags: postinstall waituntilterminated runascurrentuser; Check: NeedsTectonic
Filename: "powershell.exe"; \
  Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\installer\extras.ps1"" -Program git -AppDir ""{app}"" {code:GitScope}"; \
  Description: "{cm:InstallGit}"; Flags: postinstall waituntilterminated runascurrentuser; Check: NeedsGit
Filename: "{app}\Kvasir.exe"; Description: "{cm:LaunchProgram,Kvasir}"; Flags: postinstall nowait skipifsilent unchecked

[UninstallDelete]
; O Tectonic baixado pela caixinha fica em {app}\tools e sai junto com o app.
Type: filesandordirs; Name: "{app}\tools"

[Code]
function OnPath(FileName: String): Boolean;
begin
  Result := FileSearch(FileName, GetEnv('PATH')) <> '';
end;

function NeedsTectonic: Boolean;
begin
  Result := not FileExists(ExpandConstant('{app}\tools\tectonic\tectonic.exe')) and not OnPath('tectonic.exe');
end;

function NeedsGit: Boolean;
begin
  Result := not OnPath('git.exe');
end;

{ O Git entra do mesmo jeito que o Kvasir: só para o usuário ou para todos. }
function GitScope(Param: String): String;
begin
  if IsAdminInstallMode then
    Result := '-AllUsers'
  else
    Result := '';
end;
