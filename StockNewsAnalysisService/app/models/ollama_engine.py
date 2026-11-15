from __future__ import annotations

import json
import logging
import urllib.error
import urllib.request
from uuid import UUID

from app.models.engine import RelevancePrediction, SentimentPrediction
from app.schemas.matching import CompanyCandidate, MatchLevel
from app.schemas.sentiment import SentimentLabel

logger = logging.getLogger(__name__)

# poziom dopasowania (po polsku) → enum
_LEVELS: dict[str, MatchLevel] = {
    "temat": MatchLevel.TOPIC,
    "wzmianka": MatchLevel.MENTION,
    "brak": MatchLevel.NONE,
}

_REL_SYSTEM = (
    "Jesteś analitykiem giełdowym. Klasyfikujesz rolę WSKAZANEJ SPÓŁKI w artykule. Zasady:\n"
    "- 'temat' TYLKO gdy artykuł jest GŁÓWNIE o tej spółce (to ona jest bohaterem tekstu).\n"
    "- 'wzmianka' gdy spółka jest jedynie wspomniana ubocznie, w wyliczeniu, na liście notowań "
    "lub obok wielu innych spółek — nawet jeśli podano jej kurs.\n"
    "- 'brak' gdy artykuł w ogóle nie dotyczy tej spółki (błędne dopasowanie nazwy).\n"
    "Bądź rygorystyczny: większość spółek w tekstach zbiorczych to 'wzmianka', nie 'temat'. "
    "Odpowiadasz wyłącznie w formacie JSON."
)

_REL_SCHEMA = {
    "type": "object",
    "properties": {
        "level": {"type": "string", "enum": ["temat", "wzmianka", "brak"]},
        "reason": {"type": "string"},
    },
    "required": ["level", "reason"],
}


def _build_relevance_prompt(context: str, company_name: str) -> str:
    return (
        f"Spółka: {company_name}\n\n"
        f"Treść wiadomości:\n{context}\n\n"
        'Zwróć JSON o polach:\n'
        '{"level": "temat" (artykuł jest GŁÓWNIE o tej spółce), "wzmianka" (tylko wspomniana, '
        'w wyliczeniu lub na liście notowań) lub "brak" (artykuł nie dotyczy tej spółki), '
        '"reason": jedno krótkie zdanie po polsku uzasadniające.}'
    )


# Few-shot: uczy 4.5B rozróżnienia temat vs wzmianka vs brak (kluczowe dla list notowań).
_REL_FEWSHOT: list[tuple[str, str]] = [
    (
        "user",
        _build_relevance_prompt(
            "WIG20 wzrósł o 1%. Wśród spółek rosły Orlen (+2%), KGHM (+1%) oraz PZU (+3%).",
            "KGHM",
        ),
    ),
    (
        "assistant",
        '{"level": "wzmianka", "reason": "KGHM pojawia się jedynie na liście spółek '
        'zmieniających kurs, nie jest tematem artykułu."}',
    ),
    (
        "user",
        _build_relevance_prompt(
            "CD Projekt ogłosił datę premiery Wiedźmina 4. Zarząd przedstawił plany rozwoju studia.",
            "CD Projekt",
        ),
    ),
    (
        "assistant",
        '{"level": "temat", "reason": "Cały artykuł dotyczy CD Projektu i jego planów."}',
    ),
    (
        "user",
        _build_relevance_prompt(
            "Grupa Azoty ma poważne problemy finansowe. Rząd planuje plan ratunkowy dla spółki chemicznej.",
            "Santander Bank Polska",
        ),
    ),
    (
        "assistant",
        '{"level": "brak", "reason": "Artykuł dotyczy Grupy Azoty; Santander nie występuje '
        'ani nie jest z nim powiązany."}',
    ),
]

# etykiety, jakich prosimy od modelu (po polsku) → enum
_LABELS: dict[str, SentimentLabel] = {
    "pozytywny": SentimentLabel.POSITIVE,
    "negatywny": SentimentLabel.NEGATIVE,
    "neutralny": SentimentLabel.NEUTRAL,
    "mieszany": SentimentLabel.MIXED,
    # awaryjnie po angielsku
    "positive": SentimentLabel.POSITIVE,
    "negative": SentimentLabel.NEGATIVE,
    "neutral": SentimentLabel.NEUTRAL,
    "mixed": SentimentLabel.MIXED,
}

_SYSTEM = (
    "Jesteś analitykiem giełdowym. Oceniasz wydźwięk wiadomości WOBEC WSKAZANEJ SPÓŁKI "
    "wyłącznie na podstawie podanej treści. Nie zgaduj faktów spoza tekstu. "
    "Odpowiadasz wyłącznie w formacie JSON."
)

# Schemat wymusza dokładne klucze i dozwolone etykiety (Ollama structured output).
# Bez tego model bywa kreatywny (np. zwraca klucz "sensity" zamiast "sentiment").
_FORMAT_SCHEMA = {
    "type": "object",
    "properties": {
        "sentiment": {
            "type": "string",
            "enum": ["pozytywny", "negatywny", "neutralny", "mieszany"],
        },
        "reason": {"type": "string"},
    },
    "required": ["sentiment", "reason"],
}


def _build_prompt(context: str, company_name: str) -> str:
    return (
        f"Spółka: {company_name}\n\n"
        f"Treść wiadomości:\n{context}\n\n"
        'Zwróć JSON o polach:\n'
        '{"sentiment": jeden z ["pozytywny","negatywny","neutralny","mieszany"], '
        '"reason": jedno krótkie zdanie po polsku uzasadniające ocenę, tylko na podstawie tekstu}'
    )


# ── Batch relevance: jedno wywołanie ocenia WSZYSTKIE spółki artykułu ──────────
_BATCH_SYSTEM = (
    "Jesteś analitykiem giełdowym. Dla podanego artykułu i listy spółek oceniasz rolę KAŻDEJ spółki. Zasady:\n"
    "- 'temat' TYLKO gdy artykuł jest GŁÓWNIE o tej spółce.\n"
    "- 'wzmianka' gdy spółka jest jedynie wspomniana, w wyliczeniu lub na liście notowań.\n"
    "- 'brak' gdy artykuł w ogóle nie dotyczy tej spółki.\n"
    "Bądź rygorystyczny: w tekstach zbiorczych większość spółek to 'wzmianka'. "
    "Zwróć ocenę dla każdej podanej spółki. Odpowiadasz wyłącznie w formacie JSON."
)

# Bez uzasadnień — matching potrzebuje tylko poziomu; krótki output = szybciej (rationale
# daje osobno krok sentymentu).
_BATCH_SCHEMA = {
    "type": "object",
    "properties": {
        "spolki": {
            "type": "array",
            "items": {
                "type": "object",
                "properties": {
                    "nazwa": {"type": "string"},
                    "poziom": {"type": "string", "enum": ["temat", "wzmianka", "brak"]},
                },
                "required": ["nazwa", "poziom"],
            },
        }
    },
    "required": ["spolki"],
}


def _build_batch_prompt(context: str, names: list[str]) -> str:
    listed = "\n".join(f"- {name}" for name in names)
    return (
        f"Treść wiadomości:\n{context}\n\n"
        f"Spółki do oceny:\n{listed}\n\n"
        'Zwróć JSON: {"spolki": [{"nazwa": dokładna nazwa z listy, '
        '"poziom": "temat"|"wzmianka"|"brak"}]}. Oceń każdą spółkę z listy.'
    )


class OllamaEngine:
    """Silnik sentymentu oparty o lokalny model przez Ollama (np. Bielik).
    Zwraca etykietę + jednozdaniowe uzasadnienie (rationale)."""

    def __init__(self, url: str, model: str, timeout_s: float, keep_alive: str = "5m") -> None:
        self._url = url.rstrip("/")
        self._model = model
        self._timeout = timeout_s
        self._keep_alive = keep_alive

    @property
    def version(self) -> str:
        return f"ollama:{self._model}"

    def predict_relevance(self, context: str, candidate: CompanyCandidate) -> RelevancePrediction:
        messages = [{"role": "system", "content": _REL_SYSTEM}]
        messages += [{"role": role, "content": content} for role, content in _REL_FEWSHOT]
        messages.append({"role": "user", "content": _build_relevance_prompt(context, candidate.name)})

        payload = {
            "model": self._model,
            "messages": messages,
            "stream": False,
            "format": _REL_SCHEMA,
            "keep_alive": self._keep_alive,
            "options": {"temperature": 0},
        }

        for attempt in range(2):
            try:
                data = json.loads(self._chat(payload))
                level = _LEVELS.get(str(data.get("level", "")).strip().lower())
                reason = str(data.get("reason", "")).strip()
                if level is not None:
                    return RelevancePrediction(
                        relevant=level != MatchLevel.NONE,
                        level=level,
                        confidence=1.0,
                        reason=reason[:1000],
                    )
                logger.warning("Ollama zwrócił nieznany poziom: %r (próba %d)", data.get("level"), attempt + 1)
            except (urllib.error.URLError, TimeoutError) as exc:
                logger.warning("Ollama niedostępny (relevance, próba %d): %s", attempt + 1, exc)
            except (json.JSONDecodeError, KeyError, ValueError) as exc:
                logger.warning("Zła odpowiedź Ollamy (relevance, próba %d): %s", attempt + 1, exc)

        # fail-soft — nie odrzucamy kandydata pochopnie: MENTION bez uzasadnienia
        logger.error("Ollama nie zwrócił poprawnego poziomu — fallback MENTION")
        return RelevancePrediction(
            relevant=True,
            level=MatchLevel.MENTION,
            confidence=0.0,
            reason="",
        )

    def predict_relevance_batch(
        self,
        context: str,
        candidates: list[tuple[UUID, str]],
    ) -> dict[UUID, RelevancePrediction]:
        """Ocena WSZYSTKICH spółek artykułu w jednym wywołaniu → dict company_id -> ocena."""
        names = [name for _, name in candidates]
        id_by_name = {name.strip().lower(): cid for cid, name in candidates}

        fewshot_user = _build_batch_prompt(
            "WIG20 wzrósł o 1%. Allegro opublikowało świetne wyniki i podniosło prognozy. "
            "Rosły też Orlen (+2%) i KGHM (+1%).",
            ["Allegro", "Orlen", "Santander Bank Polska"],
        )
        fewshot_assistant = (
            '{"spolki": ['
            '{"nazwa": "Allegro", "poziom": "temat"},'
            '{"nazwa": "Orlen", "poziom": "wzmianka"},'
            '{"nazwa": "Santander Bank Polska", "poziom": "brak"}]}'
        )

        payload = {
            "model": self._model,
            "messages": [
                {"role": "system", "content": _BATCH_SYSTEM},
                {"role": "user", "content": fewshot_user},
                {"role": "assistant", "content": fewshot_assistant},
                {"role": "user", "content": _build_batch_prompt(context, names)},
            ],
            "stream": False,
            "format": _BATCH_SCHEMA,
            "keep_alive": self._keep_alive,
            "options": {"temperature": 0},
        }

        out: dict[UUID, RelevancePrediction] = {}
        try:
            data = json.loads(self._chat(payload))
            for item in data.get("spolki", []):
                cid = id_by_name.get(str(item.get("nazwa", "")).strip().lower())
                level = _LEVELS.get(str(item.get("poziom", "")).strip().lower())
                if cid is not None and level is not None:
                    out[cid] = RelevancePrediction(
                        relevant=level != MatchLevel.NONE,
                        level=level,
                        confidence=1.0,
                        reason="",  # matching nie zapisuje uzasadnienia
                    )
        except (urllib.error.URLError, TimeoutError) as exc:
            logger.warning("Ollama niedostępny (batch relevance): %s", exc)
        except (json.JSONDecodeError, KeyError, ValueError) as exc:
            logger.warning("Zła odpowiedź Ollamy (batch relevance): %s", exc)
        return out

    def predict_sentiment(self, context: str, company_name: str) -> SentimentPrediction:
        payload = {
            "model": self._model,
            "messages": [
                {"role": "system", "content": _SYSTEM},
                {"role": "user", "content": _build_prompt(context, company_name)},
            ],
            "stream": False,
            "format": _FORMAT_SCHEMA,
            "keep_alive": self._keep_alive,
            "options": {"temperature": 0},
        }

        for attempt in range(2):
            try:
                content = self._chat(payload)
                data = json.loads(content)
                label = _LABELS.get(str(data.get("sentiment", "")).strip().lower())
                reason = str(data.get("reason", "")).strip()
                if label is not None:
                    return SentimentPrediction(
                        label=label,
                        confidence=1.0,
                        scores={label: 1.0},
                        reason=reason[:1000],
                    )
                logger.warning("Ollama zwrócił nieznaną etykietę: %r (próba %d)", data.get("sentiment"), attempt + 1)
            except (urllib.error.URLError, TimeoutError) as exc:
                logger.warning("Ollama niedostępny (próba %d): %s", attempt + 1, exc)
            except (json.JSONDecodeError, KeyError, ValueError) as exc:
                logger.warning("Zła odpowiedź Ollamy (próba %d): %s", attempt + 1, exc)

        # fail-soft — nie blokujemy pipeline'u
        logger.error("Ollama nie zwrócił poprawnego wyniku — fallback NEUTRAL")
        return SentimentPrediction(
            label=SentimentLabel.NEUTRAL,
            confidence=0.0,
            scores={SentimentLabel.NEUTRAL: 1.0},
            reason="",
        )

    def _chat(self, payload: dict) -> str:
        req = urllib.request.Request(
            f"{self._url}/api/chat",
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=self._timeout) as resp:
            body = json.loads(resp.read().decode("utf-8"))
        return body["message"]["content"]
