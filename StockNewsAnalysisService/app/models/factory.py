from app.core.config import Settings
from app.models.engine import AnalysisEngine
from app.models.heuristic_engine import HeuristicEngine
from app.models.ollama_engine import OllamaEngine
from app.models.transformers_engine import TransformersEngine


def create_engines(settings: Settings) -> tuple[AnalysisEngine, AnalysisEngine]:
    """Zwraca (silnik dopasowania, silnik sentymentu).
    Każdy może iść przez LLM (Ollama) albo klasyfikator (transformers/heuristic).
    Bazowe silniki ładujemy tylko wtedy, gdy któryś backend ich potrzebuje."""
    matching_ollama = settings.matching_backend == "ollama"
    sentiment_ollama = settings.sentiment_backend == "ollama"

    ollama: AnalysisEngine | None = None
    if matching_ollama or sentiment_ollama:
        ollama = OllamaEngine(
            settings.ollama_url,
            settings.ollama_model,
            settings.ollama_timeout_s,
            settings.ollama_keep_alive,
        )

    base_matching: AnalysisEngine | None = None
    base_sentiment: AnalysisEngine | None = None
    if not matching_ollama or not sentiment_ollama:
        base_matching, base_sentiment = _create_base_engines(settings)

    matching = ollama if matching_ollama else base_matching
    sentiment = ollama if sentiment_ollama else base_sentiment
    return matching, sentiment


def _create_base_engines(settings: Settings) -> tuple[AnalysisEngine, AnalysisEngine]:
    if settings.model_backend == "heuristic":
        engine = HeuristicEngine()
        return engine, engine

    matching = TransformersEngine(settings.matching_model_name, settings.model_device)
    if settings.sentiment_model_name == settings.matching_model_name:
        return matching, matching

    sentiment = TransformersEngine(settings.sentiment_model_name, settings.model_device)
    return matching, sentiment
