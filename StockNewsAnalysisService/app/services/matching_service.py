from collections import Counter
from uuid import UUID

from app.models.engine import AnalysisEngine, RelevancePrediction
from app.schemas.matching import (
    CompanyMatchingRequest,
    CompanyMatchingResponse,
    MatchingResult,
    MatchLevel,
)
from app.services.context_service import (
    candidate_terms,
    clean_text,
    contains_whole_phrase,
    matching_context,
    split_sentences,
)


ENUMERATION_MIN_COMPANIES = 3


class MatchingService:
    def __init__(
        self,
        engine: AnalysisEngine,
        max_context_chars: int,
        bypass_heuristics: bool = False,
    ) -> None:
        self._engine = engine
        self._max_context_chars = max_context_chars
        # gdy True (silnik LLM) — wszystkie decyzje o dopasowaniu podejmuje model,
        # bez heurystycznych skrótów (brak frazy / tylko wyliczenie)
        self._bypass_heuristics = bypass_heuristics

    @property
    def ready(self) -> bool:
        return self._engine is not None

    def analyze(self, request: CompanyMatchingRequest) -> CompanyMatchingResponse:
        sentences = split_sentences(request.content)
        head = "\n".join(part for part in (clean_text(request.title), clean_text(request.summary)) if part)

        terms_by_candidate: dict[UUID, list[str]] = {
            candidate.company_id: candidate_terms(candidate) for candidate in request.candidates
        }
        hits_by_candidate: dict[UUID, list[int]] = {
            company_id: [
                index
                for index, sentence in enumerate(sentences)
                if any(contains_whole_phrase(sentence, term) for term in terms)
            ]
            for company_id, terms in terms_by_candidate.items()
        }
        candidates_per_sentence = Counter(
            index for hits in hits_by_candidate.values() for index in set(hits)
        )

        results: list[MatchingResult] = []
        # kandydaci, którzy przeszli heurystyki i wymagają osądu modelu
        pending: list[tuple] = []  # (candidate, context, evidence)

        for candidate in request.candidates:
            context, evidence = matching_context(
                request.title,
                request.summary,
                request.content,
                candidate,
                self._max_context_chars,
            )
            terms = terms_by_candidate[candidate.company_id]
            hits = hits_by_candidate[candidate.company_id]
            in_head = any(contains_whole_phrase(head, term) for term in terms)

            # Heurystyka 1: żadnej frazy → NONE (tani filtr, model by powiedział to samo)
            if not hits and not in_head:
                results.append(
                    MatchingResult(
                        company_id=candidate.company_id,
                        relevant=False,
                        match_level=MatchLevel.NONE,
                        confidence=0.98,
                        evidence=None,
                        reason="Żadna fraza spółki nie występuje w artykule — pominięto model",
                    )
                )
                continue

            # Heurystyka 2: tylko w wyliczeniu (≥3 spółek) → MENTION bez modelu.
            # Odcina szum z list notowań — dokładnie te przypadki, które zabijały wydajność.
            only_enumerations = (
                hits
                and not in_head
                and all(
                    candidates_per_sentence[index] >= ENUMERATION_MIN_COMPANIES
                    for index in hits
                )
            )
            if only_enumerations:
                results.append(
                    MatchingResult(
                        company_id=candidate.company_id,
                        relevant=False,
                        match_level=MatchLevel.MENTION,
                        confidence=0.9,
                        evidence=sentences[hits[0]],
                        reason="Spółka występuje wyłącznie w wyliczeniu obok innych spółek",
                    )
                )
                continue

            # Reszta (proza, niejednoznaczne) → osąd modelu
            pending.append((candidate, context, evidence))

        if pending:
            results.extend(self._judge(request, pending))

        return CompanyMatchingResponse(
            article_id=request.article_id,
            results=results,
            model_version=self._engine.version,
        )

    def _judge(self, request: CompanyMatchingRequest, pending: list[tuple]) -> list[MatchingResult]:
        """Ocenia modelem kandydatów, którzy przeszli heurystyki. Batch, gdy silnik to wspiera."""
        out: list[MatchingResult] = []

        if hasattr(self._engine, "predict_relevance_batch"):
            batch = self._engine.predict_relevance_batch(
                self._article_context(request),
                [(c.company_id, c.name) for c, _, _ in pending],
            )
            for candidate, _context, evidence in pending:
                prediction = batch.get(candidate.company_id) or RelevancePrediction(
                    relevant=True, level=MatchLevel.MENTION, confidence=0.0, reason="",
                )
                out.append(self._to_result(candidate, prediction, evidence))
            return out

        for candidate, context, evidence in pending:
            prediction = self._engine.predict_relevance(context, candidate)
            out.append(self._to_result(candidate, prediction, evidence))
        return out

    @staticmethod
    def _to_result(candidate, prediction: RelevancePrediction, evidence: str | None) -> MatchingResult:
        return MatchingResult(
            company_id=candidate.company_id,
            relevant=prediction.relevant,
            match_level=prediction.level,
            confidence=prediction.confidence,
            evidence=evidence if prediction.level != MatchLevel.NONE else None,
            reason=prediction.reason,
        )

    def _article_context(self, request: CompanyMatchingRequest) -> str:
        parts = [clean_text(request.title), clean_text(request.summary), clean_text(request.content)]
        text = "\n".join(part for part in parts if part)
        cap = min(self._max_context_chars, 3000)  # trzymamy prompt w oknie kontekstu modelu
        return text[:cap]
