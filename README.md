# Sistema de Gestión de Biblioteca Digital — Microservicios

Arquitectura: **Cliente → API Gateway (NGINX :8080) → 3 microservicios Spring Boot → Redis (:6379) + PostgreSQL (:5432)**.
Los tres servicios son independientes: no se llaman entre sí.

| Servicio | Puerto | Endpoints | TTL caché |
|---|---|---|---|
| svc-catalogo | 8091 | `GET /libros/{isbn}` (caché) · `POST /libros` · `GET /catalogo/health` | 60 s |
| svc-prestamos | 8092 | `POST /prestamos` · `GET /prestamos/{id}` (caché) · `PUT /prestamos/{id}/devolver` · `GET /prestamos/health` | 60 s |
| svc-miembros | 8093 | `GET /miembros/{id}` (caché) · `POST /miembros` · `GET /miembros/health` | 120 s |

Cada servicio guarda sus datos en su propia base de PostgreSQL (`db_catalogo`, `db_prestamos`, `db_miembros`) con Spring Data JPA.
La consulta a la base mantiene la latencia de ~80 ms de la práctica guiada para que la diferencia con la caché sea visible.
Dependencias: Spring Web MVC, Spring Data Redis, Spring Data JPA, PostgreSQL, Lombok y Validation.
Cada servicio aplica el patrón *cache-aside*: busca primero en Redis; si no está, consulta la BD y guarda el resultado en Redis con su TTL.
La respuesta indica la `fuente`: `BASE DE DATOS (~80ms)` o `CACHE Redis (~2ms)`, junto con `tiempoMs`.

## Estructura

Misma estructura que la práctica guiada (svc-auth / svc-orders / svc-users):

```
BibliotecaDigital/
├── docker-compose.yml
├── nginx/nginx.conf
├── postgres/init.sql     (crea las 3 bases de datos)
├── svc-catalogo/    (Dockerfile, mvnw, pom.xml, src/main/java/com/practica/svc_catalogo)
├── svc-prestamos/   (Dockerfile, mvnw, pom.xml, src/main/java/com/practica/svc_prestamos)
└── svc-miembros/    (Dockerfile, mvnw, pom.xml, src/main/java/com/practica/svc_miembros)
```

Rutas del Gateway: `/api/catalogo/` (svc-catalogo), `/api/prestamos/` (svc-prestamos) y `/api/miembros/` (svc-miembros).
Ejemplos: `/api/catalogo/libros/{isbn}`, `/api/catalogo/health`, `/api/prestamos/{id}`, `/api/miembros/{id}`.

## Levantar todo con Docker Compose

Requisito: Docker Desktop abierto.

```bash
docker compose up --build -d
docker compose ps          # captura 2: los 5 contenedores en estado "running"
```

Para detener: `docker compose down`.

## Ejecutar en IntelliJ IDEA (opcional, para desarrollo)

1. *File → Open* y elegir la carpeta `BibliotecaDigital`. Si IntelliJ no detecta los servicios, clic derecho en el `pom.xml` de cada `svc-*` → *Add as Maven Project*.
2. Levantar solo Redis y Postgres: `docker compose up -d redis-cache postgres`.
3. Ejecutar `SvcCatalogoApplication`, `SvcPrestamosApplication` y `SvcMiembrosApplication` con el botón ▶ de cada clase.
   En local usan `localhost:6379`; en Docker usan el host `redis-cache` (variable `REDIS_HOST`).

## Pruebas a través del Gateway (puerto 8080)

Ejecutar cada GET **dos veces seguidas**: la primera muestra `BASE DE DATOS (~80ms)` y la segunda `CACHE Redis (~2ms)`.

En Windows PowerShell, usar `curl.exe` en lugar de `curl`.

### svc-catalogo
```bash
curl http://localhost:8080/api/catalogo/health
curl http://localhost:8080/api/catalogo/libros/978-3-16-148410-0
curl http://localhost:8080/api/catalogo/libros/978-3-16-148410-0
curl -X POST http://localhost:8080/api/catalogo/libros -H "Content-Type: application/json" -d "{\"isbn\":\"978-0-14-303943-3\",\"titulo\":\"El Principito\",\"autor\":\"Antoine de Saint-Exupéry\",\"genero\":\"Fábula\",\"anioPublicacion\":1943,\"copiasTotales\":4,\"copiasDisponibles\":4}"
```

### svc-prestamos
```bash
curl http://localhost:8080/api/prestamos/health
curl http://localhost:8080/api/prestamos/PRE-1001
curl http://localhost:8080/api/prestamos/PRE-1001
curl -X POST http://localhost:8080/api/prestamos -H "Content-Type: application/json" -d "{\"isbn\":\"978-3-16-148410-0\",\"miembroId\":\"M001\"}"
curl -X PUT http://localhost:8080/api/prestamos/PRE-1001/devolver
```
`PRE-1002` es un préstamo vencido de ejemplo: aparece con estado `ATRASADO`.

### svc-miembros
```bash
curl http://localhost:8080/api/miembros/health
curl http://localhost:8080/api/miembros/M001
curl http://localhost:8080/api/miembros/M001
curl -X POST http://localhost:8080/api/miembros -H "Content-Type: application/json" -d "{\"nombre\":\"Pedro Salazar\",\"email\":\"pedro.salazar@uisrael.edu.ec\",\"tipoMiembro\":\"DOCENTE\"}"
```

### Ver las claves en Redis (opcional)
```bash
docker compose exec redis-cache redis-cli KEYS "*"
docker compose exec redis-cache redis-cli TTL libro:978-3-16-148410-0
docker compose exec redis-cache redis-cli HGETALL libro:978-3-16-148410-0
```

## Datos de ejemplo cargados al iniciar

- Libros: `978-3-16-148410-0` (Cien Años de Soledad), `978-84-376-0494-7` (Rayuela), `978-9978-67-001-2` (Huasipungo, sin copias disponibles)
- Préstamos: `PRE-1001` (activo), `PRE-1002` (atrasado)
- Miembros: `M001` (Carla Mendoza, ESTUDIANTE), `M002` (Luis Andrade, DOCENTE), `M003` (Ana Torres, EXTERNO)

Los datos de ejemplo se insertan la primera vez que arranca cada servicio y quedan guardados en el volumen `postgres_data`.
Para empezar de cero: `docker compose down -v`.

## Evidencias

| Entregable | Captura |
|---|---|
| Contenedores corriendo (`docker compose ps`) | [02_docker_compose_ps.png](capturas/02_docker_compose_ps.png) |
| Flujo BASE DE DATOS → CACHE Redis | [catálogo](capturas/03_flujo_catalogo.png) · [préstamos](capturas/03_flujo_prestamos.png) · [miembros](capturas/03_flujo_miembros.png) |
| `redis-cli KEYS *` con las claves de los 3 servicios | [04_redis_keys.png](capturas/04_redis_keys.png) |
| Pruebas directas por puerto (8091, 8092, 8093) | [05_pruebas_directas.png](capturas/05_pruebas_directas.png) |
| Pruebas por el API Gateway (8080) | [catálogo](capturas/06_gateway_catalogo.png) · [préstamos](capturas/06_gateway_prestamos.png) · [miembros](capturas/06_gateway_miembros.png) |

Tiempos medidos: catálogo 161 ms → 6 ms · préstamos 104 ms → 4 ms · miembros 113 ms → 2 ms.

El documento de la actividad resuelta está en [docs/](docs/Actividad_Biblioteca_Microservicios_Resuelta.pdf).

Repositorio: https://github.com/CRONIXDOM/BibliotecaDigital
