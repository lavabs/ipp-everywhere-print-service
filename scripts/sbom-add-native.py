#!/usr/bin/env python3
"""Add the natively built dependencies to a CycloneDX SBOM produced by the Gradle plugin.

Gradle only knows about JVM artifacts. OpenSSL, libcups and libjpeg-turbo are built by CMake from
archives pinned in native/third_party/versions.cmake, so they are read from there; the archive
SHA-256 is recorded as the component hash. zlib comes from the NDK/platform and is listed without
a version of its own.

usage: sbom-add-native.py <gradle-bom.json> <output.json>
"""
import json
import re
import sys
from pathlib import Path

versions = (Path(__file__).resolve().parent.parent / "native/third_party/versions.cmake").read_text()


def var(name):
    m = re.search(r"set\(%s\s+(\S+)\)" % re.escape(name), versions)
    if not m:
        sys.exit("missing %s in versions.cmake" % name)
    return m.group(1)


def component(name, version, sha256, purl, license_id, url, website):
    return {
        "type": "library",
        "bom-ref": purl,
        "name": name,
        "version": version,
        "purl": purl,
        "hashes": [{"alg": "SHA-256", "content": sha256}],
        "licenses": [license_id],
        "externalReferences": [
            {"type": "distribution", "url": url},
            {"type": "website", "url": website},
        ],
        "properties": [{"name": "wprint:build", "value": "native, statically linked into libwprint.so"}],
    }


native = [
    component("openssl", var("OPENSSL_VERSION"), var("OPENSSL_SHA256"),
              "pkg:generic/openssl@" + var("OPENSSL_VERSION"),
              {"license": {"id": "Apache-2.0"}},
              var("OPENSSL_URL").replace("${OPENSSL_VERSION}", var("OPENSSL_VERSION")),
              "https://www.openssl.org/"),
    component("cups", var("CUPS_VERSION"), var("CUPS_SHA256"),
              "pkg:generic/cups@" + var("CUPS_VERSION"),
              {"license": {"name": "Apache-2.0 with CUPS exceptions for GPL2/LGPL2"}},
              var("CUPS_URL").replace("${CUPS_VERSION}", var("CUPS_VERSION")),
              "https://openprinting.github.io/cups/"),
    component("libjpeg-turbo", var("LIBJPEG_TURBO_VERSION"), var("LIBJPEG_TURBO_SHA256"),
              "pkg:generic/libjpeg-turbo@" + var("LIBJPEG_TURBO_VERSION"),
              {"expression": "BSD-3-Clause AND IJG AND Zlib"},
              var("LIBJPEG_TURBO_URL").replace("${LIBJPEG_TURBO_VERSION}", var("LIBJPEG_TURBO_VERSION")),
              "https://libjpeg-turbo.org/"),
]
bom = json.loads(Path(sys.argv[1]).read_text())
bom.setdefault("components", []).extend(native)
Path(sys.argv[2]).write_text(json.dumps(bom, indent=2) + "\n")
print("wrote %s with %d components" % (sys.argv[2], len(bom["components"])))
