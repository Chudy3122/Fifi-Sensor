# FifiSensor

Cyfrowe zegary na dolny ekran InTouch w **Infiniti Q50 (2014, silnik 3.7 VQ37VHR)**.
Aplikacja instaluje się z pendrive'a przez App Garage i korzysta tylko z danych, które radio InTouch
już dostaje z auta. Nie trzeba podłączać OBD ani żadnych dodatkowych urządzeń.

![Ekran główny](docs/zrzuty/jazda.png)

**Aktualna wersja: 0.13.** Gotowy plik do instalacji: [dist/fifisensor.epk](dist/fifisensor.epk).

Autor: Mateusz "Chudy" Chudaś

---

## Spis treści

- [Co to jest](#co-to-jest)
- [Co pokazuje](#co-pokazuje)
- [Zrzuty ekranu](#zrzuty-ekranu)
- [Instalacja w aucie](#instalacja-w-aucie)
- [Aktualizacja do nowej wersji](#aktualizacja-do-nowej-wersji)
- [Autostart i odinstalowanie](#autostart-i-odinstalowanie)
- [Obsługa](#obsługa)
- [Czego InTouch nie podaje](#czego-intouch-nie-podaje)
- [Bezpieczeństwo](#bezpieczeństwo)
- [Budowanie ze źródeł](#budowanie-ze-źródeł)
- [Struktura projektu](#struktura-projektu)
- [Źródła i licencje](#źródła-i-licencje)

---

## Co to jest

InTouch pierwszej generacji (Q50/Q60 2014–2015) ma w środku Androida 2.3, a App Garage pozwala instalować
na nim aplikacje w formacie `.epk`. Radio odczytuje z magistrali auta temperatury, moc, moment, bieg,
przeciążenia, ciśnienie w oponach i inne wartości. FifiSensor zbiera je w jednym sportowym ekranie
i dokłada do nich pomiar czasów, prostą hamownię i komputer trasy.

- Działa na dolnym ekranie, w poziomie (800×480).
- Wygląd w stylu drift/racing: włókno węglowe, ścięte rogi i 5 kolorów do wyboru
  (czerwony, niebieski, fioletowy, żółty, zielony).
- Interfejs po polsku.
- Tylko odczyt. Aplikacja niczego nie wysyła do auta (szczegóły w części [Bezpieczeństwo](#bezpieczeństwo)).

## Co pokazuje

### Zegary (ekran główny)

| Kafelek | Co pokazuje |
|---|---|
| Obrotomierz | Pasek od białego przez zielony, żółty i pomarańczowy do czerwonego, z płynną animacją i zapamiętanym maksimum. Q50 podaje 0 obr./min, więc obroty są **wyliczane** z mocy i momentu ECU (dopisek `SZAC.`). |
| Bieg | P, R, N, D albo M1–M7. W D aplikacja może pokazać **prawdziwy bieg**, uczy się go z jazdy w trybie M. |
| Prędkość | km/h, z opcjonalną korektą w ustawieniach. |
| Skręt | Kąt kierownicy (ok. ±500°). |
| Przeciążenie | Wykres G (gaz, hamulec, zakręty) i maksimum. |
| Olej i płyn | Temperatury ze statusem ZIMNY / OK / GORĄCY, progi do ustawienia. |
| Moc i moment ECU | Wartości liczone przez sterownik silnika; skala do 400 KM i 450 Nm. |
| Opony | Ciśnienie w każdym kole, w barach; za niskie i za wysokie zaznaczone kolorem. |
| Spalanie | Chwilowe w l/h i średnie od włączenia zapłonu. |

Kafelki ze strzałką **»** otwierają kolejne ekrany.

### Trasa

Komputer trasy liczony od włączenia zapłonu: dystans, czas, zużyte paliwo, średnie i chwilowe spalanie.
Po postoju dłuższym niż 2 minuty zaczyna się nowa trasa.

### Czasy

Pomiar przyspieszenia: 0–100, 60–100, 80–120, 100–200 km/h i 1/4 mili, z ostatnim i najlepszym wynikiem. Wybierasz test i naciskasz START,
a aplikacja podpowiada, co zrobić, i sama wykrywa start oraz metę. Nic nie mierzy się w tle,
a wyniki zapisują się od razu.

### Hamownia

Szacuje krzywą mocy i momentu na kołach z przejazdu na jednym biegu (domyślnie M3).
Uwzględnia masę auta, napęd AWD, opory toczenia i powietrza oraz bezwładność.
Pamięta 5 przejazdów i ich średnią. **Tylko na zamkniętym torze**, ekran obsługuje pasażer.

### Ustawienia (zębatka w prawym dolnym rogu)

| Zakładka | Zawartość |
|---|---|
| WYGLĄD | Kolor motywu, przyciemnienie, tryb lekki, jednostki prędkości, temperatury, mocy, momentu i ciśnienia. |
| TEMPERATURY | Progi oleju i płynu (zimny, wysoka, alarm) i limit obrotów na zimnym silniku. |
| JAZDA | Płynność obrotomierza, prawdziwy bieg w D, korekta spalania, baner ostrzeżeń, czerwone pole, progi ciśnienia opon. |
| HAMOWNIA | Masa auta z kierowcą, napęd, bieg pomiaru, moc na silniku lub kołach, straty napędu, korekta prędkości, kasowanie wyników. |
| SYSTEM | Autostart, odwrócenie osi czujników, podpowiedzi, ustawienia domyślne, odinstalowanie. |
| CZUJNIKI | Surowe dane z auta z wartościami min i maks. |
| INFO | Informacje o radiu, połączeniu z autem i testy diagnostyczne (tylko odczyt). |

Ustawienia są dostępne tylko na postoju i zapisują się od razu.

## Zrzuty ekranu

Zrzuty pochodzą z symulatora na PC. W aucie wyglądają tak samo.

| | |
|---|---|
| ![Fioletowy](docs/zrzuty/fioletowy.png) | ![Zielony](docs/zrzuty/zielony.png) |
| Motyw fioletowy | Motyw zielony |
| ![Zimny silnik](docs/zrzuty/zimny.png) | ![Trasa](docs/zrzuty/trasa.png) |
| Zimny silnik | Komputer trasy |
| ![Czasy start](docs/zrzuty/czasy_start.png) | ![Czasy wynik](docs/zrzuty/czasy_wynik.png) |
| Czasy: wybór testu | Czasy: wynik |
| ![Hamownia wynik](docs/zrzuty/hamownia_wynik.png) | ![Hamownia średnia](docs/zrzuty/hamownia_srednia.png) |
| Hamownia: przejazd | Hamownia: średnia z przejazdów |
| ![Ustawienia](docs/zrzuty/ust_wyglad.png) | ![Czujniki](docs/zrzuty/czujniki.png) |
| Ustawienia: wygląd | Surowe dane z czujników |

---

## Instalacja w aucie

### Co jest potrzebne

- Infiniti Q50/Q60 z InTouch pierwszej generacji, w którym jest **App Garage**.
- Pendrive, najlepiej mały (do 32 GB).
- Plik [dist/fifisensor.epk](dist/fifisensor.epk). Na GitHubie otwórz go i kliknij **Download raw file**.

### 1. Przygotuj pendrive

1. Sformatuj pendrive jako **FAT32**.
   W Windows: prawy przycisk na dysku > Formatuj > System plików FAT32.
   Formatowanie kasuje wszystko z pendrive'a.
2. Skopiuj `fifisensor.epk` **do katalogu głównego** pendrive'a, nie do żadnego folderu.
3. Nazwy pliku nie zmieniaj. Końcówka musi zostać `.epk`.
4. Odłącz pendrive bezpiecznie (ikona „Bezpieczne usuwanie sprzętu”).

### 2. Zainstaluj

Auto stoi zaparkowane, **silnik pracuje**, żeby nie rozładować akumulatora.

1. Włóż pendrive do portu USB w aucie.
2. Jeśli radio zapyta o *voice recognition data*, odpowiedz **No**.
3. Poczekaj, aż zniknie komunikat **Loading all apps**. Może to potrwać do minuty.
4. Na dolnym ekranie wejdź w **App Garage** > **Install Apps via USB**.
5. Wybierz **FifiSensor** i naciśnij **Install**.
6. Poczekaj do końca instalacji. **Nie wyjmuj w tym czasie pendrive'a** ani nie gaś auta.
7. Gotowe. FifiSensor pojawi się na liście aplikacji w App Garage.

### 3. Pierwsze uruchomienie

- Otwórz FifiSensor z App Garage.
- Przez kilka sekund u góry może być widać **ŁĄCZENIE Z AUTEM**. Potem pojawi się **GOTOWY** i zegary zaczną się ruszać.
- Dane przychodzą z radia mniej więcej co 0,6 s. Obrotomierz jest między nimi animowany, żeby ruszał się płynnie.
- Na początku pokaże się podpowiedź, jak przechodzić między ekranami. Wyłączysz ją w
  zębatka > SYSTEM > Podpowiedź przy starcie.
- Jeśli coś nie działa, zrób zdjęcie zakładki **INFO** w ustawieniach. Widać tam stan połączenia z autem.

## Aktualizacja do nowej wersji

Tak samo jak instalacja: nowy `fifisensor.epk` na pendrive i App Garage > Install Apps via USB.
Nowa wersja instaluje się na starą, a ustawienia i wyniki zostają.

> Aktualizacja działa tylko wtedy, gdy nowa wersja jest podpisana **tym samym kluczem** co zainstalowana
> (`signing/fifisensor.jks`, celowo nie ma go w repozytorium). Wersji zbudowanej innym kluczem nie da się
> zainstalować na starą: najpierw trzeba odinstalować starą.

## Autostart i odinstalowanie

- **Autostart** jest domyślnie wyłączony. Włączysz go w zębatka > SYSTEM > Autostart; opóźnienie startu też
  ustawisz w SYSTEM (domyślnie 30 s po uruchomieniu radia). Jeśli aplikacja 3 razy z rzędu nie uruchomi się
  poprawnie, autostart sam się wyłączy.
  InTouch ma też własny autostart: App Garage > App Garage Settings > Auto Start Setting.
- **Odinstalowanie:** zębatka > SYSTEM > ODINSTALUJ albo App Garage > App Garage Settings > All Apps > FifiSensor.

## Obsługa

- **Przesunięcie palcem w bok** przełącza ekrany: ZEGARY, TRASA, CZASY, HAMOWNIA. Na górze są też zakładki.
- **Kafelki ze strzałką »** otwierają kolejne ekrany: CZASY, MOC, SPALANIE.
- **Zębatka** w prawym dolnym rogu otwiera ustawienia (tylko na postoju).
- Skróty: kafelek OLEJ otwiera progi temperatur, a status u góry otwiera surowe czujniki.
- **Przytrzymanie obrotomierza** przez sekundę kasuje maksima.
- **Czasy od prędkości** (np. 60–100): najpierw zwolnij poniżej progu startowego. Po wyniku pomiar się wyłącza.
- **Hamownia:** olej co najmniej 80 °C, bieg z ustawień (domyślnie M3). Zacznij od około 2000–3000 obr./min
  i wciśnij gaz do oporu aż do odcięcia.

## Czego InTouch nie podaje

Sprawdzone w aucie i w dokumentacji. Tych wartości aplikacja nie pokaże, bo radio ich nie dostaje:

- **Prawdziwe obroty silnika.** Czujnik zwraca 0, więc obroty są wyliczane z mocy i momentu.
- **Temperatura skrzyni biegów (ATF).** Jest tylko w sterowniku skrzyni, dostępna przez OBD.
- **Napięcie akumulatora.** Sprawdzone w wersji 0.12: Android w radiu podaje 0 mV, a system nie ma innego odczytu.
- **Ciśnienie oleju.** W tym aucie czujnik nie podaje danych.

## Bezpieczeństwo

- Aplikacja **tylko czyta** dane, które InTouch udostępnia aplikacjom App Garage
  (uprawnienie `IVI_CAN_READ`).
- **Niczego nie wysyła na CAN**, nie zmienia oprogramowania radia ani auta, nie używa roota i nie łączy się z internetem.
- Ustawienia i pomiary dostępne są tylko na postoju.
- Pomiary czasów i hamownię wykonuj wyłącznie na zamkniętym torze. Kierowca nie obsługuje ekranu w czasie jazdy.
- Używasz na własną odpowiedzialność.

---

## Budowanie ze źródeł

Potrzebne:
- Windows.
- JDK i Android SDK. Domyślnie skrypt bierze te z Unity (`C:\Program Files\Unity\Hub\Editor\...\AndroidPlayer`);
  inne ścieżki ustawisz zmiennymi `FIFI_JDK` i `FIFI_SDK`. Potrzebne są build-tools i `android.jar`.
- Python 3 z pakietami `cryptography`, `pillow` i `numpy`.

```bat
python -m venv .venv
.venv\Scripts\pip install cryptography pillow numpy

.venv\Scripts\python build.py            :: testy, podgląd, APK i EPK -> build\fifisensor.epk
.venv\Scripts\python build.py --preview  :: tylko testy i obrazki w build\preview
symulator.bat                            :: podgląd na PC, mysz działa jak palec, dane zmyślone
```

Co robi `build.py`, po kolei:
1. Testy i obrazki podglądu.
2. Kompilacja Javy (javac, potem d8) pod Androida 2.3, API 10.
3. Pakowanie zasobów (aapt).
4. Podpis APK (v1 + v2).
5. Opakowanie w EPK dla App Garage (`tools/epk.py`).

Przy pierwszym buildzie skrypt tworzy klucz `signing/fifisensor.jks`. **Zachowaj go**: bez niego nowe wersje
nie zainstalują się na starą (zob. [Aktualizacja](#aktualizacja-do-nowej-wersji)).

Ikony aplikacji (`assets/app`, `res/drawable-nodpi/ic_launcher.png`) generuje `tools/icons.py`
z oryginałów w `assets`.

## Struktura projektu

```
AndroidManifest.xml     pakiet pl.fifisensor.dash, Android 2.3 (API 10), dolny ekran
src/pl/fifisensor/dash/
  MainActivity.java     odbiór czujników InTouch, ponowne łączenie, odświeżanie ekranu
  BootReceiver.java     autostart z zabezpieczeniem przed pętlą
  VehicleData.java      zbieranie danych z auta, wyliczanie obrotów, korekty
  Frame.java            wartości gotowe do wyświetlenia
  DashView.java         widok i rysowanie
  Renderer.java         zegary, ustawienia, alarmy
  PerfView.java         ekrany TRASA, CZASY, HAMOWNIA
  Perf.java             pomiar czasów i hamownia
  Trip.java             komputer trasy i spalanie
  Gears.java            nauka prawdziwego biegu w D
  Ui.java               ekrany, dotyk, gesty, animacja
  Settings.java         lista ustawień
  Config.java           zapis i odczyt ustawień
  Probe.java            testy diagnostyczne w INFO (tylko odczyt)
test/                   testy jednostkowe
preview/                symulator na PC (Java2D w miejscu android.graphics)
tools/epk.py            pakowanie APK do formatu EPK App Garage
tools/icons.py          generowanie ikon
keys/obu_cert.pem       publiczny certyfikat App Garage (z bugjosh/appgarage-dash)
assets/                 fonty, oryginały grafik, ikony aplikacji (assets/app)
dist/fifisensor.epk     gotowa paczka do instalacji
docs/zrzuty/            zrzuty ekranu
```

## Źródła i licencje

- Format EPK i publiczny certyfikat: [bugjosh/appgarage-dash](https://github.com/bugjosh/appgarage-dash) (MIT),
  licencja w `third_party/LICENSE-appgarage-dash.txt`.
- Znaczenie czujników VQ37VHR i wyliczanie obrotów: [rayrmzz/Q50-Telemetry](https://github.com/rayrmzz/Q50-Telemetry) (MIT),
  licencja w `third_party/LICENSE-Q50-Telemetry.txt`.
- Fonty Barlow Condensed i Chakra Petch (SIL Open Font License), licencje w `assets/fonts`.

Projekt nie jest związany z Infiniti ani Nissanem. Nazwy InTouch i App Garage należą do ich właścicieli.
