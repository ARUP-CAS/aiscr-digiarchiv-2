# Digitální archiv AMČR

[![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.8329064.svg)](https://doi.org/10.5281/zenodo.8329064) [![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

[ENGLISH VERSION HERE](README_en.md)

```text
Language entry scope: Agents MUST use README_en.md for operational instructions. This README.md is human-facing Czech only; align with the English twin when meaning changes.
```

Digitální archiv Archeologické mapy České republiky (AMČR) je webová aplikace určená k prohlížení informací o archeologických výzkumech, lokalitách a nálezech, provozovaná Archeologickými ústavy AV ČR v Praze a Brně.  
Archivy těchto institucí obsahují dokumentaci terénních archeologických výzkumů na území ČR od r. 1919 do současnosti.  
Databáze AMČR a související dokumenty tvoří největší soubor archeologických dat dotýkajících se Česka.

Digitální archiv AMČR obsahuje různé druhy záznamů — jednotlivé archeologické dokumenty (texty, terénní fotografie, letecké snímky, mapy a plány, digitální data), projekty, terénní akce, archeologické lokality, evidenci samostatných nálezů i knihovnu 3D modelů.  
Data a popisné údaje jsou průběžně přebírány z AMČR, s níž je Digitální archiv propojen také uživatelskými účty.

Obsažená data jsou zveřejňována v souladu s politikou otevřeného přístupu k informacím a se souhlasem držitelů autorských práv.  
Většina dat je přístupná každému uživateli, dokumenty jsou obvykle dostupné po registraci uživatelského účtu a menší část údajů slouží pouze odborníkům z oprávněných archeologických organizací.

Digitální archiv AMČR je součástí Archeologického informačního systému České republiky (AIS CR) zapsaného do Cestovní mapy velkých výzkumných infrastruktur ČR.

> Do verze v1.x.x byla aplikace vyvíjena v repozitáři: https://github.com/ARUP-CAS/aiscr-digiarchiv/

---

## Odkazy

- **Produkční aplikace:** https://digiarchiv.aiscr.cz/
- **AMČR (zdrojový systém):** https://amcr.aiscr.cz/
- **AMČR API:** https://api.aiscr.cz/
- **Uživatelská nápověda:** https://amcr-help.aiscr.cz/
- **AIS CR:** https://www.aiscr.cz/

**Externí API:** Tato aplikace poskytuje File API a backend pro OAI-PMH; spotřebovává data a uživatele z AMČR (amcr.aiscr.cz). Kanonická dokumentace všech AMČR API (OAI-PMH, File API, Auth API) je v repozitáři [aiscr-api-home](https://github.com/ARUP-CAS/aiscr-api-home) a na https://api.aiscr.cz/ — nepřepisujte definice endpointů zde.

---

## Technologický stack

| Vrstva | Technologie |
| --- | --- |
| Backend | Java / Jakarta Servlet |
| Vyhledávání | Apache Solr |
| Datové transformace | XSLT 3.0 (Saxon-HE 13.1) |
| Frontend | Angular 21 (TypeScript, SCSS) |
| CI/CD | GitHub Actions |
| Generování náhledů | ThumbnailsGenerator (standalone Java) |

---

## Struktura repozitáře

```text
aiscr-digiarchiv-2/
├── .github/              # GitHub Actions CI/CD workflows
├── ThumbnailsGenerator/  # Standalone Java utilita pro generování náhledů
├── solr/                 # Konfigurace Apache Solr (schémata, configsets)
├── web/                  # Hlavní webová aplikace
│   ├── src/main/java/        # Java backend (Spring)
│   ├── src/main/resources/   # Konfigurace, XSLT transformace
│   ├── src/main/ng/          # Angular frontend (TypeScript, SCSS)
│   ├── src/main/webapp/      # JSP / web deskriptory (NENÍ frontend)
│   └── src/test/             # (aktuálně neexistuje — bez Java testů)
├── .agents/              # Dokumentace a konfigurace pro AI agenty
├── AGENTS.md             # Pravidla a instrukce pro AI coding agenty
├── CITATION.cff          # Citační metadata
├── CODEOWNERS            # Pravidla pro vlastníky kódu
└── README.md             # Tento soubor
```

---

## Vývojové prostředí

### Prerekvizity

- Java 21+
- Maven 3.8+
- Node.js 18+ a npm (pro Angular frontend)

### Spuštění lokálně

```bash
# 1. Sestavit webovou aplikaci (WAR)
cd web
mvn clean package
# Výstupní WAR nasaďte do servlet kontejneru podle lokální infrastruktury

# 2. Sestavit frontend (je-li potřeba odděleně)
cd src/main/ng
npm install
npm run build
```

### Konfigurace prostředí

Citlivé hodnoty (API klíče, hesla, connection strings) se **nikdy necommitují**.  
Použijte proměnné prostředí pro citlivé hodnoty.

---

## Testování

```bash
# Unit testy (Java)
cd web && mvn test

# Integrační testy
cd web && mvn verify

# TypeScript build check
npm run build
```

---

## Větve a workflow

| Větev | Prostředí | Popis |
| --- | --- | --- |
| `dev` | Staging | Aktivní vývoj, integrace nových funkcí |
| `main` | Stabilní | Stabilizovaný kód, příprava na release |

Nové funkce a opravy se vyvíjejí v `dev`.  
Do `main` se merguje teprve po stabilizaci — výhradně lidským reviewerem.  
Release je vytvářen z tagovaného commitu na `main` (sémantické verzování `v4.x.x`).

Viz `CONTRIBUTING.md` pro podrobný vývojový postup.

---

## AI agenti

Repozitář obsahuje konfiguraci pro AI coding agenty (OpenAI Codex, Claude Code a další):

- `AGENTS.md` — pravidla a konvence pro agenty
- `.agents/` — průběžné audity, analýzy a backlog

---

## Citace

```markdown
AIS CR: Digitální archiv AMČR. [cit. YYYY-MM-DD].
Dostupné z: https://digiarchiv.aiscr.cz/
DOI: 10.5281/zenodo.8329064
```

Viz také `CITATION.cff`.

---

## Licence

[GPL-3.0](LICENSE)  
© [Archeologický ústav AV ČR, Praha, v.v.i.](https://www.arup.cas.cz/)  
© [Archeologický ústav AV ČR, Brno, v.v.i.](https://www.arub.cz/)
