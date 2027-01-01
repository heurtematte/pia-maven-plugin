package org.eclipse.csi.pia.transport;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.cert.CertPathBuilderException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import org.eclipse.csi.pia.transport.Answer.Failure;

/** Calls a server over HTTPS. It sets everything that protects a token itself, and trusts no default of the JDK. */
public final class Transport {
    /** Java remembers for 10 seconds that a name was not found, so the second pause is longer. */
    private static final List<Duration> PAUSES = List.of(Duration.ofSeconds(3), Duration.ofSeconds(10));

    private final Duration connectLimit;
    private final Duration answerLimit;
    private final Function<URI, Optional<ProxySetting>> proxies;

    /**
     * Creates a transport for all calls of a publication.
     *
     * @param connectLimit the time limit for the connection of each attempt
     * @param answerLimit the time limit for sending the request and for the complete answer
     * @param proxies finds the proxy for an address
     */
    public Transport(Duration connectLimit, Duration answerLimit, Function<URI, Optional<ProxySetting>> proxies) {
        this.connectLimit = connectLimit;
        this.answerLimit = answerLimit;
        this.proxies = proxies;
    }

    /**
     * Sends a GET request, at most three times.
     *
     * @param address an address without a {@linkplain Address#problem problem}
     * @param headers the headers of the request
     * @param repeat which results allow another attempt
     * @return the result of the last attempt
     */
    public Attempts get(URI address, Map<String, String> headers, Predicate<Answer> repeat) {
        // With an empty body, the client asks for its length, so the plugin sees when the connection is complete.
        return repeated("GET", address, headers, BodyPublishers::noBody, repeat);
    }

    /**
     * Sends a POST request, at most three times.
     *
     * @param address an address without a {@linkplain Address#problem problem}
     * @param headers the headers of the request
     * @param body creates the body of one attempt
     * @param repeat which results allow another attempt
     * @return the result of the last attempt
     */
    public Attempts post(
            URI address, Map<String, String> headers, Supplier<BodyPublisher> body, Predicate<Answer> repeat) {
        return repeated("POST", address, headers, body, repeat);
    }

    /**
     * Finds the proxy that a call uses.
     *
     * @param address the address of the server
     * @return the proxy, or nothing. An address of this machine never uses one
     */
    public Optional<ProxySetting> proxy(URI address) {
        return Address.isLoopback(address) ? Optional.empty() : proxies.apply(address);
    }

    private Attempts repeated(
            String method,
            URI address,
            Map<String, String> headers,
            Supplier<BodyPublisher> body,
            Predicate<Answer> repeat) {
        Answer answer = attempt(method, address, headers, body);
        int number = 1;
        for (Duration pause : PAUSES) {
            if (!repeat.test(answer)) {
                break;
            }
            try {
                Thread.sleep(pause.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new Attempts(Answer.none(answer.bodyRequested(), Failure.INTERRUPTED), number);
            }
            answer = attempt(method, address, headers, body);
            number++;
        }
        return new Attempts(answer, number);
    }

    /** One call or, if a proxy asks for a login and may have it, two. Both share the limit for the connection. */
    private Answer attempt(String method, URI address, Map<String, String> headers, Supplier<BodyPublisher> body) {
        long end = System.nanoTime() + connectLimit.toNanos();
        Optional<ProxySetting> proxy = proxy(address);
        Answer first = call(method, address, headers, body.get(), proxy, false, end);
        boolean mayLogIn = first.failure() == Failure.NONE
                && !first.bodyRequested()
                && first.proxyRefusal().isEmpty();
        return mayLogIn ? call(method, address, headers, body.get(), proxy, true, end) : first;
    }

    private Answer call(
            String method,
            URI address,
            Map<String, String> headers,
            BodyPublisher content,
            Optional<ProxySetting> proxy,
            boolean logIn,
            long end) {
        OnceBody body = new OnceBody(content);
        HttpRequest.Builder request =
                HttpRequest.newBuilder(address).method(method, body).header("User-Agent", "pia-maven-plugin");
        headers.forEach(request::header);
        if (logIn) {
            // The JDK sends this header only to the proxy.
            request.header("Proxy-Authorization", ProxyLogin.header(proxy.orElseThrow()));
        }
        HttpClient client = client(proxy);
        HttpRequest ready = request.build();
        CompletableFuture<HttpResponse<LimitedBody.Content>> call = new CompletableFuture<>();
        // Not with sendAsync: it delivers the answer in a thread that the whole Java process shares. If another plugin
        // keeps these threads busy, an answer that has arrived would look like a missing one.
        Thread sender = new Thread(() -> send(client, ready, call), "pia-maven-plugin");
        sender.setDaemon(true);
        sender.start();
        try {
            return answer(
                    call,
                    body,
                    end,
                    headersOfTheProxy -> ProxyLogin.refusal(headersOfTheProxy, proxy.orElseThrow(), logIn));
        } catch (TimeoutException e) {
            return Answer.none(true, Failure.ANSWER_LIMIT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Answer.none(!body.lock(), Failure.INTERRUPTED);
        } catch (ExecutionException e) {
            return failed(e, body);
        } finally {
            // This ends the call if it still runs.
            sender.interrupt();
        }
    }

    private static void send(
            HttpClient client, HttpRequest request, CompletableFuture<HttpResponse<LimitedBody.Content>> call) {
        try {
            call.complete(client.send(request, head -> new LimitedBody()));
        } catch (IOException | InterruptedException | RuntimeException | Error e) {
            call.completeExceptionally(e);
        }
    }

    /** The limits of the client itself cover neither the lookup of the name nor a slow answer. */
    private Answer answer(
            CompletableFuture<HttpResponse<LimitedBody.Content>> call,
            OnceBody body,
            long end,
            Function<List<String>, Optional<ProxyRefusal>> login)
            throws InterruptedException, ExecutionException, TimeoutException {
        try {
            CompletableFuture.anyOf(call, body.started()).get(end - System.nanoTime(), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            if (body.lock()) {
                return Answer.none(false, Failure.CONNECT_LIMIT);
            }
            // The client has asked in the last moment.
        }
        HttpResponse<LimitedBody.Content> response = call.get(answerLimit.toNanos(), TimeUnit.NANOSECONDS);
        if (body.lock()) {
            // Only a proxy can answer before the client has asked for the body.
            Optional<ProxyRefusal> refusal = login.apply(response.headers().allValues("Proxy-Authenticate"));
            return new Answer(false, response.statusCode(), "", "", new byte[0], false, refusal, Failure.NONE);
        }
        HttpHeaders headers = response.headers();
        return new Answer(
                true,
                response.statusCode(),
                headers.firstValue("X-Request-ID").orElse(""),
                headers.firstValue("Location").orElse(""),
                response.body().bytes(),
                response.body().cut(),
                Optional.empty(),
                Failure.NONE);
    }

    /** Uses only the types of the exceptions, because their messages can contain a header or a text of the server. */
    private static Answer failed(ExecutionException failure, OnceBody body) {
        boolean notVerified = false;
        for (Throwable reason = failure.getCause(); reason != null; reason = reason.getCause()) {
            if (reason instanceof Error error) {
                // Such as a lack of memory in a thread of the client. This is no result of the call.
                throw error;
            }
            notVerified |= reason instanceof CertificateException
                    || reason instanceof CertPathBuilderException
                    || reason instanceof CertPathValidatorException;
        }
        boolean nothingSent = body.lock();
        if (notVerified) {
            return Answer.none(!nothingSent, Failure.NOT_VERIFIED);
        }
        return Answer.none(!nothingSent, nothingSent ? Failure.NO_CONNECTION : Failure.LOST);
    }

    /** A new client for each call, so no request depends on a connection that the server is just closing. */
    private static HttpClient client(Optional<ProxySetting> proxy) {
        try {
            // Another plugin can have replaced the default context, and a Java property can switch off the default
            // check.
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, null, null);
            SSLParameters parameters = context.getDefaultSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            return HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .sslContext(context)
                    .sslParameters(parameters)
                    .proxy(proxy.<ProxySelector>map(setting -> ProxySelector.of(
                                    InetSocketAddress.createUnresolved(setting.host(), setting.port())))
                            .orElse(HttpClient.Builder.NO_PROXY))
                    .build();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("This Java installation cannot create a TLS context");
        }
    }
}
