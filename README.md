# KeepClose

API WhatsApp auto-hebergee basee sur [Baileys](https://github.com/WhiskeySockets/Baileys). Envoyez des messages texte, vocaux (TTS ElevenLabs), images, documents et videos via WhatsApp. Gerez vos contacts iCloud, suivez les statistiques d'envoi et pilotez tout depuis une interface web.

---

## Architecture

```
┌──────────────┐      HTTP       ┌──────────────────┐      HTTP       ┌─────────────────┐
│   Frontend   │ ◄─────────────► │  Kotlin Backend  │ ◄─────────────► │ Baileys Sidecar │
│  (Web UI)    │   :8080/api/v1  │   Ktor + Netty   │   :3001         │  Node.js 20     │
└──────────────┘                 │                  │                 │  WhatsApp Web   │
                                 │  SQLite (Exposed)│                 └─────────────────┘
                                 │  JWT Auth        │                         │
                                 │  BCrypt          │                    WhatsApp
                                 └──────────────────┘                    Servers
```

| Composant | Techno | Role |
|---|---|---|
| **Backend API** | Kotlin 2, Ktor 2.3, Netty | Endpoints REST, auth, persistance, stats |
| **Sidecar WhatsApp** | Node.js 20, Baileys 7 | Connexion WhatsApp Web, envoi/reception |
| **Base de donnees** | SQLite + Exposed ORM | Messages, utilisateurs, cles API |
| **Auth** | JWT (HMAC-SHA256) + BCrypt | Sessions web + cles API multi-cles |
| **TTS** | ElevenLabs API | Generation de vocaux |
| **Contacts** | iCloud CardDAV | Synchronisation contacts iPhone |

---

## Demarrage rapide

### 1. Configuration

```bash
cp .env.example .env
```

Variables **obligatoires** au premier demarrage :

```env
ADMIN_EMAIL=admin@example.com
ADMIN_PASSWORD=un-mot-de-passe-fort
JWT_SECRET=votre-secret-jwt-genere-avec-openssl-rand-hex-64
```

### 2. Lancement avec Docker

```bash
docker compose up -d
```

L'API est accessible sur `http://localhost:8080`.

### 3. Premier login

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "admin@example.com", "password": "un-mot-de-passe-fort"}'
```

Vous recevez un token JWT a utiliser dans le header `Authorization: Bearer <token>`.

---

## Variables d'environnement

| Variable | Defaut | Description |
|---|---|---|
| `ADMIN_EMAIL` | - | Email du compte admin (seed au 1er demarrage) |
| `ADMIN_PASSWORD` | - | Mot de passe admin |
| `JWT_SECRET` | auto-genere | Secret HMAC-SHA256 pour les JWT |
| `JWT_EXPIRATION_HOURS` | `24` | Duree de vie des tokens (heures) |
| `CORS_ORIGIN` | `*` | Origins autorisees (separer par virgule) |
| `DATABASE_PATH` | `/data/keepclose.db` | Chemin du fichier SQLite |
| `ELEVENLABS_API_KEY` | - | Cle API ElevenLabs (optionnel) |
| `ELEVENLABS_DEFAULT_VOICE_ID` | - | ID voix par defaut |
| `ICLOUD_EMAIL` | - | Apple ID pour CardDAV (optionnel) |
| `ICLOUD_APP_PASSWORD` | - | Mot de passe specifique app |
| `MEDIA_STORAGE_PATH` | `/data/media` | Stockage medias (images, docs, videos) |
| `API_KEY` | - | Cle API legacy (migree auto en DB) |

---

## Authentification

Deux modes d'authentification coexistent :

### Session JWT (interface web)

```
Authorization: Bearer eyJhbGciOiJIUzI1NiIs...
```

Obtenu via `POST /api/v1/auth/login`. Expire apres 24h (configurable). Invalidation instantanee au logout via increment du `tokenVersion` en base.

### Cle API (integrations programmatiques)

```
X-API-Key: kc_a1b2c3d4e5f6...
```

Creee via `POST /api/v1/api-keys`. Le hash SHA-256 est stocke en base, la cle en clair n'est retournee **qu'une seule fois** a la creation. A chaque requete, `last_used_at` est mis a jour.

### Matrice d'acces

| Endpoints | Session JWT | Cle API |
|---|:---:|:---:|
| `/api/v1/auth/*` | - (public) | - |
| `/api/v1/api-keys` | oui | - |
| `/api/v1/whatsapp/*` | oui | - |
| `/api/v1/integrations/*` | oui | - |
| `/api/v1/stats/*` | oui | - |
| `/api/v1/messages` | oui | oui |
| `/api/v1/contacts` | oui | oui |

---

## Format des erreurs

Toutes les erreurs suivent le meme format :

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Le champ 'to' est requis",
    "details": null
  }
}
```

Codes HTTP utilises : `200`, `201`, `400`, `401`, `403`, `404`, `429`, `500`.

---

## Endpoints — Reference complete

> Base URL : `http://localhost:8080/api/v1`
>
> Swagger/OpenAPI : voir [`openapi.yaml`](./openapi.yaml)

---

### Sante

#### `GET /health`

Verifie que le backend et le sidecar Baileys fonctionnent.

```bash
curl http://localhost:8080/health
```

```json
{
  "status": "ok",
  "baileys": "connected"
}
```

---

### Auth

#### `POST /api/v1/auth/login`

Connexion avec email et mot de passe. Retourne un token JWT.

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "admin@example.com",
    "password": "mon-mot-de-passe"
  }'
```

**Reponse `200 OK` :**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VySWQiOiI1NTBlODQwMC1lMjliLTQxZDQtYTcxNi00NDY2NTU0NDAwMDAiLCJlbWFpbCI6ImFkbWluQGV4YW1wbGUuY29tIiwidG9rZW5WZXJzaW9uIjowfQ.abc123",
  "user": {
    "id": "550e8400-e29b-41d4-a716-446655440000",
    "email": "admin@example.com"
  }
}
```

**Reponse `401 Unauthorized` :**
```json
{
  "error": {
    "code": "INVALID_CREDENTIALS",
    "message": "Invalid email or password"
  }
}
```

---

#### `POST /api/v1/auth/logout`

Invalide tous les tokens JWT en cours. Necessite `Authorization: Bearer <token>`.

```bash
curl -X POST http://localhost:8080/api/v1/auth/logout \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "message": "Logged out successfully"
}
```

---

#### `GET /api/v1/auth/me`

Retourne les informations de l'utilisateur connecte.

```bash
curl http://localhost:8080/api/v1/auth/me \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "email": "admin@example.com"
}
```

---

### Cles API

#### `GET /api/v1/api-keys`

Liste toutes les cles API. La cle complete n'est **jamais** retournee, seulement les 4 derniers caracteres.

```bash
curl http://localhost:8080/api/v1/api-keys \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
[
  {
    "id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
    "label": "Production",
    "lastFour": "f6a9",
    "createdAt": "2025-01-15T10:30:00",
    "lastUsedAt": "2025-01-20T14:22:35"
  },
  {
    "id": "b2c3d4e5-f6a7-8901-bcde-f12345678901",
    "label": "Customer.io Webhook",
    "lastFour": "3b7e",
    "createdAt": "2025-01-18T09:00:00",
    "lastUsedAt": null
  }
]
```

---

#### `POST /api/v1/api-keys`

Cree une nouvelle cle API. **La cle en clair n'est retournee qu'ici, une seule fois.**

```bash
curl -X POST http://localhost:8080/api/v1/api-keys \
  -H "Authorization: Bearer eyJhbGci..." \
  -H "Content-Type: application/json" \
  -d '{"label": "Mon integration"}'
```

**Reponse `201 Created` :**
```json
{
  "id": "c3d4e5f6-a7b8-9012-cdef-123456789012",
  "label": "Mon integration",
  "key": "kc_a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2"
}
```

---

#### `DELETE /api/v1/api-keys/:id`

Revoque une cle API. Toute requete future avec cette cle sera refusee.

```bash
curl -X DELETE http://localhost:8080/api/v1/api-keys/c3d4e5f6-a7b8-9012-cdef-123456789012 \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "message": "API key revoked"
}
```

**Reponse `404 Not Found` :**
```json
{
  "error": {
    "code": "NOT_FOUND",
    "message": "API key not found"
  }
}
```

---

### WhatsApp

#### `GET /api/v1/whatsapp/status`

Retourne l'etat de la connexion WhatsApp.

```bash
curl http://localhost:8080/api/v1/whatsapp/status \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse quand connecte :**
```json
{
  "status": "connected",
  "phoneNumber": "33612345678",
  "profileName": "Mon Business",
  "profilePicture": "https://pps.whatsapp.net/v/t61.24694-24/..."
}
```

**Reponse quand deconnecte :**
```json
{
  "status": "disconnected",
  "phoneNumber": null,
  "profileName": null,
  "profilePicture": null
}
```

**Reponse en attente de QR :**
```json
{
  "status": "waiting_for_qr",
  "phoneNumber": null,
  "profileName": null,
  "profilePicture": null
}
```

---

#### `GET /api/v1/whatsapp/qr`

Flux SSE (Server-Sent Events) qui envoie chaque nouveau QR code en temps reel. Le QR se regenere toutes les ~20s. Le flux se ferme automatiquement a la connexion reussie ou apres 5 min de timeout.

```bash
curl -N http://localhost:8080/api/v1/whatsapp/qr \
  -H "Authorization: Bearer eyJhbGci..." \
  -H "Accept: text/event-stream"
```

**Evenements recus :**

```
data: {"type":"qr","qr":"2@ABC123...","status":null}

data: {"type":"qr","qr":"2@DEF456...","status":null}

data: {"type":"connected","qr":null,"status":{"status":"connected","phoneNumber":null,"profileName":null,"profilePicture":null}}
```

Types d'evenements : `qr`, `connected`, `disconnected`, `timeout`.

---

#### `POST /api/v1/whatsapp/logout`

Deconnecte la session WhatsApp. Necessite un nouveau scan QR pour se reconnecter.

```bash
curl -X POST http://localhost:8080/api/v1/whatsapp/logout \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "message": "WhatsApp disconnected"
}
```

---

### Messages

#### `POST /api/v1/messages` — Envoi texte

```bash
curl -X POST http://localhost:8080/api/v1/messages \
  -H "Content-Type: application/json" \
  -H "X-API-Key: kc_a1b2c3d4..." \
  -d '{
    "to": "+33612345678",
    "type": "TEXT",
    "text": {
      "body": "Bonjour ! Comment ca va ?"
    }
  }'
```

**Reponse `200 OK` :**
```json
{
  "success": true,
  "messageId": "d4e5f6a7-b8c9-0123-def4-567890abcdef"
}
```

---

#### `POST /api/v1/messages` — Envoi vocal (TTS)

```bash
curl -X POST http://localhost:8080/api/v1/messages \
  -H "Content-Type: application/json" \
  -H "X-API-Key: kc_a1b2c3d4..." \
  -d '{
    "to": "+33612345678",
    "type": "AUDIO",
    "audio": {
      "source": "TTS",
      "tts": {
        "text": "Salut ! J espere que tu vas bien.",
        "voiceId": "VOICE_ID_OPTIONNEL",
        "speed": 1.12,
        "stability": 0.8,
        "similarityBoost": 1.0,
        "style": 0.6,
        "speakerBoost": true
      }
    }
  }'
```

---

#### `POST /api/v1/messages` — Envoi vocal (pre-enregistre)

```bash
curl -X POST http://localhost:8080/api/v1/messages \
  -H "Content-Type: application/json" \
  -H "X-API-Key: kc_a1b2c3d4..." \
  -d '{
    "to": "+33612345678",
    "type": "AUDIO",
    "audio": {
      "source": "PRE_RECORDED",
      "preRecordedId": "welcome_message"
    }
  }'
```

---

#### `POST /api/v1/messages` — Envoi image

```bash
curl -X POST http://localhost:8080/api/v1/messages \
  -H "Content-Type: application/json" \
  -H "X-API-Key: kc_a1b2c3d4..." \
  -d '{
    "to": "+33612345678",
    "type": "IMAGE",
    "image": {
      "url": "https://example.com/photo.jpg",
      "caption": "Regarde cette photo !"
    }
  }'
```

---

#### `POST /api/v1/messages` — Envoi document

```bash
curl -X POST http://localhost:8080/api/v1/messages \
  -H "Content-Type: application/json" \
  -H "X-API-Key: kc_a1b2c3d4..." \
  -d '{
    "to": "+33612345678",
    "type": "DOCUMENT",
    "document": {
      "url": "https://example.com/facture.pdf",
      "filename": "facture-janvier.pdf",
      "caption": "Voici votre facture"
    }
  }'
```

---

#### `POST /api/v1/messages` — Envoi video

```bash
curl -X POST http://localhost:8080/api/v1/messages \
  -H "Content-Type: application/json" \
  -H "X-API-Key: kc_a1b2c3d4..." \
  -d '{
    "to": "+33612345678",
    "type": "VIDEO",
    "video": {
      "url": "https://example.com/demo.mp4",
      "caption": "Demo du produit"
    }
  }'
```

**Reponse `200 OK` (identique pour tous les types) :**
```json
{
  "success": true,
  "messageId": "d4e5f6a7-b8c9-0123-def4-567890abcdef"
}
```

**Reponse `500` en cas d'erreur :**
```json
{
  "success": false,
  "messageId": null,
  "error": "WhatsApp not connected. Status: disconnected"
}
```

> **Limites WhatsApp :** 16 Mo pour images/videos/audio, 100 Mo pour documents.

---

#### `GET /api/v1/messages`

Liste paginee des messages avec filtres.

**Parametres de requete :**

| Parametre | Defaut | Description |
|---|---|---|
| `page` | `1` | Numero de page |
| `limit` | `50` | Messages par page (max 100) |
| `status` | - | `QUEUED`, `SENT`, `DELIVERED`, `READ`, `FAILED` |
| `type` | - | `TEXT`, `AUDIO`, `IMAGE`, `DOCUMENT`, `VIDEO` |
| `recipient` | - | Recherche partielle sur le numero |
| `search` | - | Recherche full-text (texte, numero, nom) |
| `dateFrom` | - | Date debut (`YYYY-MM-DD`) |
| `dateTo` | - | Date fin (`YYYY-MM-DD`) |
| `source` | - | `API`, `BROADCAST`, `SCHEDULED` |
| `sortBy` | `createdAt` | Champ de tri (`createdAt`, `sentAt`, `status`, `type`) |
| `sortOrder` | `desc` | `asc` ou `desc` |

```bash
curl "http://localhost:8080/api/v1/messages?page=1&limit=20&status=SENT&type=TEXT&dateFrom=2025-01-01" \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "data": [
    {
      "id": "d4e5f6a7-b8c9-0123-def4-567890abcdef",
      "recipientPhone": "+33612345678",
      "recipientName": null,
      "type": "TEXT",
      "contentText": "Bonjour !",
      "mediaUrl": null,
      "mediaLocalPath": null,
      "ttsConfig": null,
      "status": "DELIVERED",
      "errorMessage": null,
      "apiKeyId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
      "apiKeyLabel": "Production",
      "source": "API",
      "broadcastId": null,
      "scheduledId": null,
      "whatsappMessageId": "BAE5F2A1B3C4D5E6",
      "queuedAt": "2025-01-20T14:30:00",
      "sentAt": "2025-01-20T14:30:01",
      "deliveredAt": "2025-01-20T14:30:05",
      "readAt": null,
      "failedAt": null,
      "createdAt": "2025-01-20T14:30:00"
    }
  ],
  "pagination": {
    "page": 1,
    "limit": 20,
    "total": 142,
    "totalPages": 8
  }
}
```

---

#### `GET /api/v1/messages/:id`

Detail complet d'un message.

```bash
curl http://localhost:8080/api/v1/messages/d4e5f6a7-b8c9-0123-def4-567890abcdef \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :** meme format qu'un element de la liste ci-dessus.

**Reponse `404 Not Found` :**
```json
{
  "error": {
    "code": "NOT_FOUND",
    "message": "Message not found"
  }
}
```

---

#### `POST /api/v1/messages/:id/resend`

Renvoie un message existant (reprend le payload original).

```bash
curl -X POST http://localhost:8080/api/v1/messages/d4e5f6a7-b8c9-0123-def4-567890abcdef/resend \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "success": true,
  "messageId": "e5f6a7b8-c9d0-1234-ef56-7890abcdef12"
}
```

---

### Statistiques

#### `GET /api/v1/stats/overview`

KPIs globaux.

```bash
curl http://localhost:8080/api/v1/stats/overview \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "messagesToday": 23,
  "messagesThisWeek": 156,
  "messagesThisMonth": 487,
  "messagesTotal": 2341,
  "deliveryRate": 94.2,
  "readRate": 67.8,
  "totalContacts": 312
}
```

---

#### `GET /api/v1/stats/messages`

Messages par periode. Parametres : `granularity` (`day`|`week`|`month`), `dateFrom`, `dateTo`.

```bash
curl "http://localhost:8080/api/v1/stats/messages?granularity=day&dateFrom=2025-01-15&dateTo=2025-01-20" \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "data": [
    { "period": "2025-01-15", "count": 45 },
    { "period": "2025-01-16", "count": 32 },
    { "period": "2025-01-17", "count": 58 },
    { "period": "2025-01-18", "count": 12 },
    { "period": "2025-01-19", "count": 27 },
    { "period": "2025-01-20", "count": 41 }
  ]
}
```

---

#### `GET /api/v1/stats/types`

Repartition des messages par type. Parametres : `dateFrom`, `dateTo`.

```bash
curl "http://localhost:8080/api/v1/stats/types?dateFrom=2025-01-01" \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "data": [
    { "type": "TEXT", "count": 1205 },
    { "type": "AUDIO", "count": 834 },
    { "type": "IMAGE", "count": 198 },
    { "type": "DOCUMENT", "count": 67 },
    { "type": "VIDEO", "count": 37 }
  ]
}
```

---

#### `GET /api/v1/stats/delivery`

Taux de livraison et lecture par periode. Parametres : `granularity`, `dateFrom`, `dateTo`.

```bash
curl "http://localhost:8080/api/v1/stats/delivery?granularity=week&dateFrom=2025-01-01" \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "data": [
    {
      "period": "2025-W01",
      "sent": 120,
      "delivered": 115,
      "read": 89,
      "deliveryRate": 95.8,
      "readRate": 77.4
    },
    {
      "period": "2025-W02",
      "sent": 98,
      "delivered": 92,
      "read": 71,
      "deliveryRate": 93.9,
      "readRate": 77.2
    }
  ]
}
```

---

### Integrations

#### `GET /api/v1/integrations/status`

Etat des services tiers connectes.

```bash
curl http://localhost:8080/api/v1/integrations/status \
  -H "Authorization: Bearer eyJhbGci..."
```

**Reponse `200 OK` :**
```json
{
  "elevenlabs": {
    "connected": true,
    "voice": {
      "id": "pNInz6obpgDQGcFmaJgB",
      "name": "Thomas"
    },
    "remainingCharacters": 48500,
    "characterLimit": 100000
  },
  "icloud": {
    "connected": true,
    "contactCount": 142
  }
}
```

**Reponse quand non configure :**
```json
{
  "elevenlabs": {
    "connected": false,
    "voice": null,
    "remainingCharacters": null,
    "characterLimit": null
  },
  "icloud": {
    "connected": false,
    "contactCount": null
  }
}
```

---

### Contacts iCloud

#### `POST /api/v1/contacts`

Cree ou met a jour un contact iCloud (upsert par numero de telephone).

```bash
curl -X POST http://localhost:8080/api/v1/contacts \
  -H "Content-Type: application/json" \
  -H "X-API-Key: kc_a1b2c3d4..." \
  -d '{
    "userId": "cus_abc123",
    "phoneNumber": "+33612345678",
    "displayName": "Jean Dupont",
    "email": "jean@example.com",
    "organization": "Acme Corp",
    "title": "Client Premium",
    "urls": [
      { "url": "https://dashboard.stripe.com/customers/cus_abc123", "label": "Stripe" }
    ],
    "notes": "Client depuis janvier 2025"
  }'
```

**Reponse `201 Created` (nouveau contact) :**
```json
{
  "success": true,
  "contactId": "550e8400-e29b-41d4-a716-446655440000",
  "updated": false
}
```

**Reponse `200 OK` (contact mis a jour) :**
```json
{
  "success": true,
  "contactId": "550e8400-e29b-41d4-a716-446655440000",
  "updated": true
}
```

---

#### `DELETE /api/v1/contacts/:contactId`

```bash
curl -X DELETE http://localhost:8080/api/v1/contacts/550e8400-e29b-41d4-a716-446655440000 \
  -H "X-API-Key: kc_a1b2c3d4..."
```

**Reponse `200 OK` :**
```json
{
  "success": true
}
```

---

## Suivi de livraison (Delivery Receipts)

Les statuts des messages sont mis a jour automatiquement via les evenements Baileys `messages.update` :

| Statut Baileys | Statut KeepClose | Description |
|---|---|---|
| `2` | `SENT` | Message envoye au serveur WhatsApp |
| `3` | `DELIVERED` | Message remis au destinataire |
| `4` | `READ` | Message lu par le destinataire |

Le sidecar forward ces evenements au backend via `POST /internal/delivery-receipt`. Les timestamps correspondants (`sentAt`, `deliveredAt`, `readAt`) sont mis a jour dans la base.

---

## Structure du projet

```
keepclose/
├── src/main/kotlin/com/keepclose/
│   ├── Application.kt                 # Point d'entree, configuration
│   ├── api/
│   │   ├── Routes.kt                  # Routing principal + messages + contacts
│   │   ├── AuthRoutes.kt              # Login / Logout / Me
│   │   ├── ApiKeyRoutes.kt            # CRUD cles API
│   │   ├── WhatsAppRoutes.kt          # Status / QR SSE / Logout
│   │   ├── StatsRoutes.kt             # Statistiques
│   │   ├── IntegrationRoutes.kt       # Status integrations
│   │   └── dto/                        # Data Transfer Objects
│   ├── config/
│   │   ├── AppConfig.kt               # Variables d'environnement
│   │   ├── Auth.kt                     # JWT + API Key validation
│   │   ├── CorsConfig.kt              # Configuration CORS
│   │   └── Koin.kt                     # Injection de dependances
│   ├── domain/
│   │   ├── MessageService.kt          # Logique envoi + persistance
│   │   ├── AuthService.kt             # Logique authentification
│   │   ├── ApiKeyService.kt           # Gestion cles API
│   │   ├── StatsService.kt            # Calcul statistiques
│   │   └── model/                      # Enums, modeles domaine
│   └── infrastructure/
│       ├── database/                   # Tables Exposed + Factory SQLite
│       ├── whatsapp/BaileysClient.kt  # Client HTTP vers sidecar
│       ├── tts/ElevenLabsClient.kt    # Client ElevenLabs
│       ├── contacts/                   # Client iCloud CardDAV
│       └── storage/                    # Audio + Media storage
├── baileys-sidecar/                    # Sidecar Node.js WhatsApp
│   └── src/
│       ├── index.ts                    # Point d'entree Express
│       ├── whatsapp.ts                 # Connexion Baileys
│       ├── routes.ts                   # API sidecar
│       └── voiceDownloader.ts          # Telechargement vocaux
├── build.gradle.kts                    # Dependencies Kotlin
├── docker-compose.yml
├── Dockerfile
└── openapi.yaml                        # Specification Swagger
```

---

## Licence

Projet prive.
