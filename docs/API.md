# REST API (Spring Boot, port 8080, all under `/api`)

| Method and path | Purpose |
| --- | --- |
| `GET /rules` | All rules merged from the packs in `rules.packs`. Keys: `classes/<name>`, `spells/level-N`, `races`, `feats`, `backgrounds`, `skills`, `_packs`. Every record has a `pack` field. |
| `GET /characters` | List all characters (array of character objects) |
| `GET /characters/{id}` | One character, 404 if missing |
| `PUT /characters/{id}` | Create or replace; body is the full character JSON |
| `DELETE /characters/{id}` | Delete |

No authentication. Ids may only contain letters, digits and `-`. Storage is chosen by `store=file|db` in `application.properties`.
