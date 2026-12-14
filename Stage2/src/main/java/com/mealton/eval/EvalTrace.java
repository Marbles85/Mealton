package com.mealton.eval;

import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

import org.json.JSONObject;

import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;

/**
 * Owns the trace exporter for ONE input of an evaluation session. The OTLP
 * settings come from the course runner with every input; nothing secret is
 * stored here.
 */
final class EvalTrace implements AutoCloseable {
	private final CheckedExporter exporter;
	private final SdkTracerProvider provider;

	private EvalTrace(CheckedExporter exporter) {
		this.exporter = exporter;
		this.provider = SdkTracerProvider.builder().addSpanProcessor(SimpleSpanProcessor.create(exporter)).build();
	}

	static EvalTrace fromSettings(JSONObject settings) {
		String endpoint = settings.getString("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT");
		String protocol = settings.getString("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL");
		String headers = settings.getString("OTEL_EXPORTER_OTLP_TRACES_HEADERS");
		String prefix = "Authorization=";
		if (!protocol.equals("http/protobuf") || !headers.startsWith(prefix + "Bearer ")) {
			throw new IllegalStateException("Expected the OTLP settings from the course runner");
		}
		SpanExporter delegate = OtlpHttpSpanExporter.builder().setEndpoint(endpoint)
				.addHeader("Authorization", headers.substring(prefix.length())).setTimeout(Duration.ofSeconds(3))
				.build();
		return new EvalTrace(new CheckedExporter(delegate));
	}

	Tracer tracer() {
		return provider.get("mealton.eval");
	}

	/** Throws if the spans could not be delivered. */
	void requireDelivered() {
		boolean flushed = provider.forceFlush().join(4, TimeUnit.SECONDS).isSuccess();
		boolean delivered = !exporter.exports.isEmpty()
				&& CompletableResultCode.ofAll(exporter.exports).join(4, TimeUnit.SECONDS).isSuccess();
		if (!flushed || !delivered) {
			throw new IllegalStateException("Trace export failed");
		}
	}

	@Override
	public void close() {
		provider.close();
	}

	private static final class CheckedExporter implements SpanExporter {
		private final SpanExporter delegate;
		private final Collection<CompletableResultCode> exports = new ConcurrentLinkedQueue<>();

		CheckedExporter(SpanExporter delegate) {
			this.delegate = delegate;
		}

		@Override
		public CompletableResultCode export(Collection<SpanData> spans) {
			CompletableResultCode result = delegate.export(spans);
			exports.add(result);
			return result;
		}

		@Override
		public CompletableResultCode flush() {
			return delegate.flush();
		}

		@Override
		public CompletableResultCode shutdown() {
			return delegate.shutdown();
		}
	}
}
