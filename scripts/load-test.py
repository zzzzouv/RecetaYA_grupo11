#!/usr/bin/env python3
"""Bounded, read-only HTTP benchmark for an authorized RecetaYA environment."""
import argparse
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import json
import math
import os
import statistics
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
from urllib.request import Request, urlopen


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--url', required=True, help='URL completa GET /api/recetas')
    parser.add_argument('--requests', type=int, default=60)
    parser.add_argument('--concurrency', type=int, default=5)
    parser.add_argument('--replicas', type=int, choices=(1, 3), required=True, help='Réplicas verificadas manualmente')
    args = parser.parse_args()
    url = urlsplit(args.url)
    if url.scheme not in ('http', 'https') or not url.hostname or url.username or url.password or not url.path.endswith('/api/recetas') or url.query or url.fragment:
        parser.error('Usar URL GET /api/recetas sin credenciales, query ni fragmento')
    if not 1 <= args.concurrency <= 20 or not args.concurrency <= args.requests <= 300:
        parser.error('Máximo 300 solicitudes y 20 concurrentes')
    token = os.getenv('RECETAYA_TOKEN')
    if not token:
        parser.error('Configurar RECETAYA_TOKEN con JWT médico o farmacéutico')

    def request(_):
        start = time.perf_counter()
        try:
            with urlopen(Request(args.url, headers={'Authorization': 'Bearer ' + token}), timeout=10) as response:
                status = str(response.status)
                response.read()
        except HTTPError as error:
            status = str(error.code)
            error.close()
        except (URLError, TimeoutError, OSError):
            status = 'network_error'
        return status, (time.perf_counter() - start) * 1000

    start = time.perf_counter()
    with ThreadPoolExecutor(max_workers=args.concurrency) as pool:
        results = list(pool.map(request, range(args.requests)))
    elapsed = time.perf_counter() - start
    counts = Counter(status for status, _ in results)
    times = sorted(ms for status, ms in results if status == '200')
    print(json.dumps({'replicas_declaradas': args.replicas, 'requests': args.requests,
                      'concurrency': args.concurrency, 'status_counts': dict(counts),
                      'success_percent': round(100 * len(times) / args.requests, 2),
                      'mean_ms_success': round(statistics.mean(times), 2) if times else None,
                      'p95_ms_success': round(times[math.ceil(.95 * len(times)) - 1], 2) if times else None,
                      'requests_per_second': round(args.requests / elapsed, 2)}, indent=2))
    return 0 if len(times) == args.requests else 1


if __name__ == '__main__':
    raise SystemExit(main())
