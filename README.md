# Robot Rutin

Önálló Wear OS alkalmazás a napi rutinok időzítéséhez és hangos, rezgő riasztásához. Az alapértelmezett menetrend három magyar profilt tartalmaz; a webes szerkesztővel saját blokkokat készíthetsz.

## APK letöltése

1. A GitHub-tárház **Actions** lapján indítsd el a **Build Wear OS APK** munkafolyamatot a **Run workflow** gombbal, vagy töltsd fel a módosításaidat a `main` ágra.
2. A sikeres futásban töltsd le a `robot-routine-watch6-debug` nevű artefaktumot, majd csomagold ki az APK-t.

## Telepítés Galaxy Watch 6 órára

Kapcsold be az órán a fejlesztői beállításokat és a vezeték nélküli hibakeresést. Windows alatt telepítsd az Android Platform Tools csomagot, és párosítsd az órát az órán látható párosítási porttal és kóddal:

```powershell
.\scripts\deploy-watch6.ps1 `
  -ApkPath ".\app-debug.apk" `
  -WatchIp "192.168.1.42" `
  -ConnectPort 5555 `
  -PairPort 37000 `
  -PairCode "123456"
```

A párosítási port és kód nélkül már párosított órához csatlakozhatsz. A csatlakozási portot az óra vezeték nélküli hibakeresési képernyője mutatja:

```powershell
.\scripts\deploy-watch6.ps1 -ApkPath ".\app-debug.apk" -WatchIp "192.168.1.42" -ConnectPort 5555
```

A telepítő engedélyezi az energiatakarékossági kivételt, a pontos riasztásokat, a teljes képernyős riasztást és az értesítéseket. Az órán ellenőrizd az alkalmazás értesítési és riasztási engedélyeit, különösen ha az Android ezeket a telepítés után megerősítéshez köti.

## Menetrend szerkesztése és szinkronizálása

A `web/index.html` statikus oldalként megnyitható vagy GitHub Pages / Cloudflare Pages segítségével közzétehető. A profilválasztóval válts a három alapmenetrend között; módosítsd a blokkok idejét, hosszát, címét, utasítását és kategóriáját. A módosítások a böngésző helyi tárhelyén maradnak. JSON-t le is tölthetsz, a vágólapra másolhatsz vagy importálhatsz.

Az óra távoli frissítéséhez tedd közzé a `web/schedule.json` fájlt HTTPS-en, például a GitHub Raw szolgáltatással, majd add át az URL-t telepítéskor:

```powershell
.\scripts\deploy-watch6.ps1 `
  -ApkPath ".\app-debug.apk" `
  -WatchIp "192.168.1.42" `
  -ConnectPort 5555 `
  -SyncUrl "https://raw.githubusercontent.com/felhasznalo/menetrend/main/web/schedule.json"
```

Az óra alkalmazásában a **Szinkron** gombbal bármikor letöltheted a legújabb menetrendet. A webes szerkesztő GitHub Push beállításaiban megadható a repository, ág, fájlútvonal és egy kizárólag böngészőben tárolt, tartalomírásra jogosult fine-grained token. A tokennel a **Mentés GitHubra** gomb közvetlenül frissíti a menetrendet.
