# Lancer KeepClose en local

## Prérequis : Java (backend Kotlin)

Le backend tourne avec **JDK 17 ou 21**. Sous Windows, Gradle a besoin de `JAVA_HOME`.

### Trouver où Java est installé

Dans PowerShell :

```powershell
# Si java fonctionne déjà :
(Get-Command java).Source

# Sinon chercher les JDK installés :
Get-ChildItem -Path "C:\Program Files\Java", "C:\Program Files\Eclipse Adoptium", "C:\Program Files\Microsoft\jdk*" -ErrorAction SilentlyContinue | Where-Object { Test-Path "$($_.FullName)\bin\java.exe" }
```

Le chemin à utiliser pour `JAVA_HOME` est le **dossier du JDK** (celui qui contient `bin\java.exe`), par exemple :  
`C:\Program Files\Eclipse Adoptium\jdk-21.0.1.12-hotspot`

### Définir JAVA_HOME (pour la session en cours)

Dans PowerShell, **à chaque nouvelle ouverture de terminal** (ou une fois pour la session) :

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.1.12-hotspot"   # à adapter !
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

Remplace la valeur par le chemin réel de ton JDK.

### Définir JAVA_HOME de façon permanente (recommandé)

1. Touche **Windows** → taper **Variables d’environnement** → **Modifier les variables d’environnement système**.
2. Sous **Variables utilisateur** (ou **Variables système**), cliquer **Nouvelle**.
3. Nom : `JAVA_HOME`  
   Valeur : le chemin du JDK (ex. `C:\Program Files\Eclipse Adoptium\jdk-21.0.1.12-hotspot`).
4. Sélectionner la variable **Path** → **Modifier** → **Nouvelle** → ajouter : `%JAVA_HOME%\bin`.
5. Valider par **OK** partout, **fermer puis rouvrir** le terminal (ou Cursor).

### Option : script pour la session en cours

À la racine du projet, tu peux lancer (une fois par terminal) :

```powershell
. .\scripts\set-java-env.ps1
```

Le script cherche un JDK 17 ou 21 dans les emplacements courants et définit `JAVA_HOME` et `Path` pour la session. Ensuite lance `npm run dev`.

### Vérifier

```powershell
echo $env:JAVA_HOME
java -version
.\gradlew.bat -version
```

Tu dois voir la version de Java et celle de Gradle.

---

## Installation (une fois)

### 1. Dépendances à la racine

À la racine du projet :

```powershell
npm install
```

Cela installe uniquement `concurrently` (pas le sidecar), ce qui évite les erreurs de chemins longs sous Windows.

### 2. Dépendances du sidecar Baileys

Dans le dossier du sidecar (pour que `npm run dev` fonctionne avec TypeScript à la volée) :

```powershell
cd baileys-sidecar
npm install
cd ..
```

Si `npm install` dans le sidecar échoue avec des erreurs **TAR_ENTRY_ERROR** ou **ENOTEMPTY** (fréquent sous Windows) :

1. **Supprimer** le dossier `baileys-sidecar\node_modules` (et éventuellement `baileys-sidecar\package-lock.json` pour repartir de zéro).

2. **Activer les chemins longs** (PowerShell en admin) :
   ```powershell
   git config --system core.longpaths true
   ```

3. **Réinstaller** dans le sidecar :
   ```powershell
   cd baileys-sidecar
   npm install
   cd ..
   ```

4. Si ça échoue encore, placer le projet dans un chemin plus court (ex. `C:\kc`) puis refaire les étapes.

---

## Lancer l’appli

À la racine, avec un fichier `.env` configuré (voir `.env.example`) :

```powershell
npm run dev
```

Cela démarre en parallèle le **sidecar** (port 3001) et le **backend** (port 8080).

---

## Lancer séparément

- **Sidecar seul :** `npm run sidecar`
- **Backend seul :** `npm run backend`

Le backend a besoin que le sidecar tourne sur `http://localhost:3001`.
