#!/usr/bin/env bash
set -euo pipefail

docker build -t recetaya/auth:local ./ms-auth-01/auth
docker build -t recetaya/recetas:local ./ms-rec-01/rec
docker build -t recetaya/inventario:local ./ms-inv-01/inv
docker build -t recetaya/dispensacion:local ./ms-disp-01/disp
