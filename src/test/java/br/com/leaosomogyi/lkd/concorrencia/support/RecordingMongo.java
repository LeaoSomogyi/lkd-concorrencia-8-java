package br.com.leaosomogyi.lkd.concorrencia.support;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.bson.BsonObjectId;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoExceptionTranslator;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions.BigDecimalRepresentation;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

import com.mongodb.MongoClientSettings;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.InsertOneResult;
import com.mongodb.client.result.UpdateResult;

import br.com.leaosomogyi.lkd.concorrencia.config.AuditingConfig;
import br.com.leaosomogyi.lkd.concorrencia.config.MongoConfig;
import br.com.leaosomogyi.lkd.concorrencia.repository.ProductRepository;

/**
 * O Spring Data de VERDADE (proxy do repository, fragmento, {@code MongoTemplate}, mapeamento, auditoria) sobre um driver de
 * mentira, que anota cada comando e devolve o que o teste mandar. É o que permite conferir, sem Mongo, a consulta que um
 * método derivado gera ou o {@code $inc} que ninguém escreveu.
 */
@SuppressWarnings("unchecked")
public final class RecordingMongo implements AutoCloseable {

    /** Uma chamada ao driver: {@code find}, {@code sort}, {@code findOneAndUpdate}... */
    public record Call(String method, List<Object> args) {

        /** O filtro, o documento ou o update, já com nomes BSON e valores convertidos. */
        public Document document(int index) {
            return (Document) args.get(index);
        }
    }

    private final List<Call> calls = new ArrayList<>();
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();

    /** O que o próximo {@code find} encontra. */
    public List<Document> found = List.of();
    /** O que o próximo {@code findOneAndUpdate} devolve ({@code null} = nada casou). */
    public Document modified;
    /** Quantos documentos o próximo {@code replaceOne} ou {@code deleteMany} acerta. */
    public long matched = 1;

    /** Nome do índice -> erro que o Mongo devolveria ao criá-lo. */
    public final Map<String, RuntimeException> indexFailures = new HashMap<>();

    public RecordingMongo(Clock clock) {
        // Registrado antes, este relógio vence o @Bean clock() do AuditingConfig.
        context.registerBean("clock", Clock.class, () -> clock);
        context.registerBean("mongoMappingContext", MongoMappingContext.class, () -> mappingContext(conversions()));
        context.registerBean(MappingMongoConverter.class,
                () -> converter(context.getBean(MongoMappingContext.class), conversions()));
        context.registerBean("mongoTemplate", MongoTemplate.class,
                () -> new MongoTemplate(databaseFactory(), context.getBean(MappingMongoConverter.class)));
        context.register(AuditingConfig.class, MongoConfig.class, Repositories.class);
        context.refresh();
    }

    @EnableMongoRepositories(basePackageClasses = ProductRepository.class)
    static class Repositories {
    }

    public ProductRepository repository() {
        return context.getBean(ProductRepository.class);
    }

    public MongoTemplate template() {
        return context.getBean(MongoTemplate.class);
    }

    public List<String> methods() {
        return calls.stream().map(Call::method).toList();
    }

    public List<Call> calls(String method) {
        return calls.stream().filter(call -> call.method().equals(method)).toList();
    }

    public Call call(String method) {
        return calls.stream().filter(call -> call.method().equals(method)).findFirst()
                .orElseThrow(() -> new AssertionError(method + " não foi chamado; chamados: " + methods()));
    }

    @Override
    public void close() {
        context.close();
    }

    // ------------------------------------------------------------------------------------ mapeamento, como o Boot monta

    /** Conversor com a configuração do {@code application.yml} ({@code representation.big-decimal: decimal128}). */
    public static MappingMongoConverter converter() {
        return converter(BigDecimalRepresentation.DECIMAL128);
    }

    public static MappingMongoConverter converter(BigDecimalRepresentation representation) {
        MongoCustomConversions conversions = conversions(representation);
        MappingMongoConverter converter = converter(mappingContext(conversions), conversions);
        converter.afterPropertiesSet();
        return converter;
    }

    private static MongoCustomConversions conversions() {
        return conversions(BigDecimalRepresentation.DECIMAL128);
    }

    private static MongoCustomConversions conversions(BigDecimalRepresentation representation) {
        return MongoCustomConversions.create(adapter -> adapter.bigDecimal(representation));
    }

    private static MongoMappingContext mappingContext(MongoCustomConversions conversions) {
        MongoMappingContext context = new MongoMappingContext();
        context.setAutoIndexCreation(false);
        context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        return context;
    }

    private static MappingMongoConverter converter(MongoMappingContext context, MongoCustomConversions conversions) {
        MappingMongoConverter converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, context);
        converter.setCustomConversions(conversions);
        return converter;
    }

    // ------------------------------------------------------------------------------------ driver de mentira

    private MongoDatabaseFactory databaseFactory() {
        MongoCollection<?> collection = proxy(MongoCollection.class, (proxy, method, args) -> switch (method.getName()) {
            case "find" -> record("find", args, cursor());
            case "insertOne" -> {
                Document document = (Document) args[0];
                document.putIfAbsent("_id", new ObjectId()); // é o driver que gera o _id
                yield record("insertOne", args, InsertOneResult.acknowledged(new BsonObjectId(document.getObjectId("_id"))));
            }
            case "replaceOne" -> record("replaceOne", args, UpdateResult.acknowledged(matched, matched, null));
            case "deleteMany" -> record("deleteMany", args, DeleteResult.acknowledged(matched));
            case "findOneAndUpdate" -> record("findOneAndUpdate", args, modified);
            case "createIndex" -> {
                record("createIndex", args, null);
                RuntimeException failure = indexFailures.get(((IndexOptions) args[1]).getName());
                if (failure != null) {
                    throw failure;
                }
                yield ((IndexOptions) args[1]).getName();
            }
            default -> {
                if (method.getName().startsWith("with")) {
                    yield proxy; // withReadPreference, withWriteConcern...
                }
                throw new UnsupportedOperationException("RecordingMongo: " + method);
            }
        });
        MongoDatabase database = proxy(MongoDatabase.class, (proxy, method, args) -> switch (method.getName()) {
            case "getCollection" -> collection;
            case "getCodecRegistry" -> MongoClientSettings.getDefaultCodecRegistry();
            case "getName" -> "lkd";
            default -> throw new UnsupportedOperationException("RecordingMongo: " + method);
        });
        return proxy(MongoDatabaseFactory.class, (proxy, method, args) -> switch (method.getName()) {
            case "getMongoDatabase" -> database;
            case "getCodecRegistry" -> MongoClientSettings.getDefaultCodecRegistry();
            case "getExceptionTranslator" -> new MongoExceptionTranslator();
            case "isTransactionActive" -> false;
            default -> throw new UnsupportedOperationException("RecordingMongo: " + method);
        });
    }

    /** {@code sort}, {@code skip}, {@code limit}... são anotados. */
    private FindIterable<?> cursor() {
        return proxy(FindIterable.class, (proxy, method, args) -> switch (method.getName()) {
            case "iterator", "cursor" -> mongoCursor(found.iterator());
            case "first" -> found.isEmpty() ? null : found.getFirst();
            default -> record(method.getName(), args, proxy);
        });
    }

    private static MongoCursor<?> mongoCursor(Iterator<Document> documents) {
        return proxy(MongoCursor.class, (proxy, method, args) -> switch (method.getName()) {
            case "hasNext" -> documents.hasNext();
            case "next" -> documents.next();
            case "available" -> 0;
            case "close" -> null;
            default -> throw new UnsupportedOperationException("RecordingMongo: " + method);
        });
    }

    private Object record(String method, Object[] args, Object result) {
        calls.add(new Call(method, args == null ? List.of() : new ArrayList<>(Arrays.asList(args))));
        return result;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "toString" -> "RecordingMongo " + type.getSimpleName();
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> handler.invoke(proxy, method, args);
                }));
    }
}
