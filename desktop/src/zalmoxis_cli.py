"""
Zalmoxis Desktop CLI (Phase 8 Desktop Mode)
Provides personal computer CLI for memory exploration, document ingestion,
and local skill execution without needing cloud infrastructure.
"""

import argparse
import json
import os
import sys

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../core/memory/src")))
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../core/ingestion/src")))
from memory_engine import MemoryEngine
from ingestion_engine import DocumentIngestionEngine


class ZalmoxisCLI:
    def __init__(self, db_path: str = "zalmoxis_desktop.db"):
        self.db_path = db_path
        self.memory = MemoryEngine(db_path)
        self.ingestion = DocumentIngestionEngine()

    def handle_ingest(self, file_path: str) -> dict:
        if not os.path.exists(file_path):
            raise FileNotFoundError(f"File not found: {file_path}")
        with open(file_path, "rb") as f:
            data = f.read()
        filename = os.path.basename(file_path)
        result = self.ingestion.ingest_bytes(data, filename)

        # Store as memory node
        node = self.memory.insert_node(
            layer="semantic_fact",
            scope_user="desktop-owner",
            scope_client="desktop-app",
            content=f"Imported {filename} ({result.document_class}): {result.extracted_text[:200]}...",
            source_type="document_import",
            source_uri=file_path,
            provenance_sha256=result.document_sha256,
        )
        return {
            "status": "ingested",
            "document_sha256": result.document_sha256,
            "document_class": result.document_class,
            "entities_count": len(result.entities),
            "amounts_count": len(result.amounts),
            "obligations_count": len(result.obligations),
            "memory_node_id": node.id,
        }

    def handle_search(self, query: str) -> list:
        nodes = self.memory.list_nodes("desktop-owner", "desktop-app", status="active")
        matches = [n for n in nodes if query.lower() in n.content.lower()]
        return [{"id": n.id, "layer": n.layer, "content": n.content} for n in matches]

    def handle_status(self) -> dict:
        nodes = self.memory.list_nodes("desktop-owner", "desktop-app", status="active")
        return {
            "status": "active",
            "platform": "desktop",
            "total_active_memories": len(nodes),
            "db_path": self.db_path,
        }


def main():
    parser = argparse.ArgumentParser(description="Zalmoxis Desktop CLI")
    subparsers = parser.add_subparsers(dest="command")

    # Ingest
    ingest_p = subparsers.add_parser("ingest")
    ingest_p.add_argument("file", help="Path to document to ingest")

    # Search
    search_p = subparsers.add_parser("search")
    search_p.add_argument("query", help="Text search query")

    # Status
    subparsers.add_parser("status")

    args = parser.parse_args()
    cli = ZalmoxisCLI()

    if args.command == "ingest":
        res = cli.handle_ingest(args.file)
        print(json.dumps(res, indent=2))
    elif args.command == "search":
        res = cli.handle_search(args.query)
        print(json.dumps(res, indent=2))
    elif args.command == "status":
        res = cli.handle_status()
        print(json.dumps(res, indent=2))
    else:
        parser.print_help()


if __name__ == "__main__":
    main()
