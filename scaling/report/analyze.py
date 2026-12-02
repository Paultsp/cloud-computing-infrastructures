#!/usr/bin/env python3
"""Analyse des mesures produites par client.sh / parallel.sh.

usage: analyze.py LABEL DIR [DIR ...]

Lit tous les fichiers client#*.dat de DIR (lignes "real 0m1.234s"), affiche
moyenne / p95 / p99 / debit, et ecrit fig_LABEL_hist.pdf (distribution) et
fig_LABEL_time.pdf (latence au cours du temps, un point par requete).
"""
import glob
import re
import sys

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

REAL = re.compile(r"real\s+(\d+)m([\d.,]+)s")


def read_dat(path):
    out = []
    for line in open(path):
        m = REAL.search(line)
        if m:
            out.append(60 * int(m.group(1)) + float(m.group(2).replace(",", ".")))
    return out


def main(label, dirs):
    files = sorted(f for d in dirs for f in glob.glob(f"{d}/client#*.dat"))
    if not files:
        sys.exit("aucun fichier client#*.dat trouve")
    clients = [read_dat(f) for f in files]
    lat = np.array([x for c in clients for x in c])
    # Pas d'horodatage dans les .dat : le temps d'un client est la somme de ses
    # latences, et la duree totale de la charge est celle du client le plus lent.
    makespan = max(sum(c) for c in clients)
    print(f"{label}: {len(clients)} client(s), {len(lat)} requetes")
    print(f"moyenne {lat.mean():.3f}s  p95 {np.percentile(lat, 95):.3f}s  "
          f"p99 {np.percentile(lat, 99):.3f}s  debit {len(lat) / makespan:.2f} req/s")
    print(f"LaTeX: {label} & {lat.mean():.2f} & {np.percentile(lat, 95):.2f} & "
          f"{np.percentile(lat, 99):.2f} & {len(lat) / makespan:.2f} \\\\")

    fig, ax = plt.subplots(figsize=(3.3, 2.2))
    ax.hist(lat, bins=30, color="#4477aa")
    ax.axvline(np.percentile(lat, 95), color="k", ls="--", lw=0.8, label="p95")
    ax.set_xlabel("latence (s)")
    ax.set_ylabel("requêtes")
    ax.legend()
    fig.tight_layout()
    fig.savefig(f"fig_{label}_hist.pdf")

    fig, ax = plt.subplots(figsize=(3.3, 2.2))
    for c in clients:
        ax.plot(np.cumsum(c), c, ".", ms=2, color="#4477aa", alpha=0.6)
    ax.set_xlabel("temps depuis le début (s)")
    ax.set_ylabel("latence (s)")
    fig.tight_layout()
    fig.savefig(f"fig_{label}_time.pdf")


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2:])
