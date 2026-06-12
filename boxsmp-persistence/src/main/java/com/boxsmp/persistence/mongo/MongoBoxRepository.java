package com.boxsmp.persistence.mongo;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.api.box.BoxRole;
import com.boxsmp.api.geometry.BoxHome;
import com.boxsmp.api.repository.BoxRepository;
import com.boxsmp.api.repository.RepositoryException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.ReplaceOptions;
import org.bson.Document;
import org.bson.conversions.Bson;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

public final class MongoBoxRepository implements BoxRepository {

    private final MongoClient client;
    private final MongoCollection<Document> collection;
    private final MongoCollection<Document> consumedCells;
    private final Executor executor;

    public MongoBoxRepository(String uri, String database, String collectionName, Executor executor) {
        this.client = MongoClients.create(uri);
        MongoDatabase db = client.getDatabase(database);
        this.collection = db.getCollection(collectionName);
        this.consumedCells = db.getCollection(collectionName + "_consumed_cells");
        this.executor = executor;
    }

    @Override
    public CompletableFuture<Void> initialize() {
        return runAsync(() -> {
            collection.createIndex(Indexes.ascending("owner"), new IndexOptions().unique(true));
            collection.createIndex(Indexes.ascending("members.playerId"));
            collection.createIndex(Indexes.descending("level"));
        });
    }

    @Override
    public CompletableFuture<Void> save(Box box) {
        return runAsync(() -> collection.replaceOne(
                Filters.eq("_id", box.id().toString()),
                toDocument(box),
                new ReplaceOptions().upsert(true)));
    }

    @Override
    public CompletableFuture<Void> delete(UUID boxId) {
        return runAsync(() -> collection.deleteOne(Filters.eq("_id", boxId.toString())));
    }

    @Override
    public CompletableFuture<Void> saveConsumedCell(long cellKey) {
        return runAsync(() -> consumedCells.replaceOne(
                Filters.eq("_id", cellKey),
                new Document("_id", cellKey),
                new ReplaceOptions().upsert(true)));
    }

    @Override
    public CompletableFuture<Set<Long>> findConsumedCells() {
        return supplyAsync(() -> {
            Set<Long> cells = new HashSet<>();
            for (Document doc : consumedCells.find()) {
                cells.add(doc.getLong("_id"));
            }
            return cells;
        });
    }

    @Override
    public CompletableFuture<Optional<Box>> findById(UUID boxId) {
        return findOne(Filters.eq("_id", boxId.toString()));
    }

    @Override
    public CompletableFuture<Optional<Box>> findByOwner(UUID ownerId) {
        return findOne(Filters.eq("owner", ownerId.toString()));
    }

    @Override
    public CompletableFuture<Optional<Box>> findByMember(UUID playerId) {
        return findOne(Filters.eq("members.playerId", playerId.toString()));
    }

    @Override
    public CompletableFuture<List<Box>> findAll() {
        return supplyAsync(() -> {
            List<Box> boxes = new ArrayList<>();
            for (Document doc : collection.find()) {
                boxes.add(fromDocument(doc));
            }
            return boxes;
        });
    }

    @Override
    public CompletableFuture<List<Box>> topByLevel(int limit) {
        return supplyAsync(() -> {
            List<Box> boxes = new ArrayList<>();
            for (Document doc : collection.find().sort(new Document("level", -1).append("createdAt", 1))
                    .limit(Math.max(1, limit))) {
                boxes.add(fromDocument(doc));
            }
            return boxes;
        });
    }

    @Override
    public CompletableFuture<Long> count() {
        return supplyAsync(collection::countDocuments);
    }

    @Override
    public void close() {
        client.close();
    }

    private CompletableFuture<Optional<Box>> findOne(Bson filter) {
        return supplyAsync(() -> {
            Document doc = collection.find(filter).first();
            return doc == null ? Optional.<Box>empty() : Optional.of(fromDocument(doc));
        });
    }

    @SuppressWarnings("unchecked")
    private Box fromDocument(Document doc) {
        Box box = new Box(
                UUID.fromString(doc.getString("_id")),
                doc.getString("name"),
                UUID.fromString(doc.getString("owner")),
                doc.getInteger("level", 1),
                doc.getString("world"),
                doc.getInteger("gridX", 0),
                doc.getInteger("gridZ", 0),
                doc.getInteger("centerX", 0),
                doc.getInteger("centerZ", 0),
                Instant.ofEpochMilli(doc.getLong("createdAt")));

        Document home = doc.get("home", Document.class);
        if (home != null) {
            box.home(new BoxHome(home.getString("world"),
                    home.getDouble("x"), home.getDouble("y"), home.getDouble("z"),
                    home.get("yaw", Number.class).floatValue(),
                    home.get("pitch", Number.class).floatValue()));
        }

        List<Document> members = (List<Document>) doc.get("members", List.class);
        if (members != null) {
            for (Document m : members) {
                box.putMember(new BoxMember(
                        UUID.fromString(m.getString("playerId")),
                        BoxRole.valueOf(m.getString("role")),
                        Instant.ofEpochMilli(m.getLong("joinedAt"))));
            }
        }

        List<String> bans = (List<String>) doc.get("bans", List.class);
        if (bans != null) {
            bans.forEach(b -> box.ban(UUID.fromString(b)));
        }
        return box;
    }

    private Document toDocument(Box box) {
        Document doc = new Document("_id", box.id().toString())
                .append("name", box.name())
                .append("owner", box.owner().toString())
                .append("level", box.level())
                .append("world", box.world())
                .append("gridX", box.gridX())
                .append("gridZ", box.gridZ())
                .append("centerX", box.centerX())
                .append("centerZ", box.centerZ())
                .append("createdAt", box.createdAt().toEpochMilli());

        box.home().ifPresent(home -> doc.append("home", new Document("world", home.world())
                .append("x", home.x()).append("y", home.y()).append("z", home.z())
                .append("yaw", home.yaw()).append("pitch", home.pitch())));

        List<Document> members = new ArrayList<>();
        for (BoxMember member : box.members()) {
            members.add(new Document("playerId", member.playerId().toString())
                    .append("role", member.role().name())
                    .append("joinedAt", member.joinedAt().toEpochMilli()));
        }
        doc.append("members", members);

        List<String> bans = new ArrayList<>();
        box.bans().forEach(b -> bans.add(b.toString()));
        doc.append("bans", bans);

        return doc;
    }

    private CompletableFuture<Void> runAsync(Runnable action) {
        return CompletableFuture.runAsync(() -> {
            try {
                action.run();
            } catch (RuntimeException e) {
                throw new RepositoryException("Mongo update failed", e);
            }
        }, executor);
    }

    private <T> CompletableFuture<T> supplyAsync(Supplier<T> supplier) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return supplier.get();
            } catch (RuntimeException e) {
                throw new RepositoryException("Mongo query failed", e);
            }
        }, executor);
    }
}
