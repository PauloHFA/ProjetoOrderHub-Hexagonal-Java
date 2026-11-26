package com.orderhub.adapters.out.persistence;

import com.orderhub.application.port.out.PedidoRepository;
import com.orderhub.domain.pedido.ItemDoPedido;
import com.orderhub.domain.pedido.Pedido;
import com.orderhub.domain.pedido.StatusDoPedido;
import com.orderhub.domain.shared.Dinheiro;
import com.orderhub.domain.shared.Email;
import com.orderhub.domain.shared.Identificadores.ClienteId;
import com.orderhub.domain.shared.Identificadores.PedidoId;
import com.orderhub.domain.shared.Identificadores.Sku;
import com.orderhub.domain.shared.Instante;
import com.orderhub.domain.shared.Quantidade;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador Secundário de Persistência JDBC (ARQ-40 a ARQ-43).
 * Implementa PedidoRepository utilizando PostgreSQL e Spring JdbcTemplate.
 */
public class PedidoRepositoryJdbc implements PedidoRepository {

    private final JdbcTemplate jdbcTemplate;

    public PedidoRepositoryJdbc(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private UUID toUuid(String val) {
        try {
            return UUID.fromString(val);
        } catch (IllegalArgumentException e) {
            return UUID.nameUUIDFromBytes(val.getBytes(StandardCharsets.UTF_8));
        }
    }

    @Override
    public Optional<Pedido> buscarPorId(PedidoId id) {
        UUID pedidoUuid = toUuid(id.getValor());
        String sqlPedido = "SELECT id, cliente_id, cliente_email, status, total_valor, total_moeda, versao, criado_em, atualizado_em FROM pedidos WHERE id = ?";

        List<PedidoCabecalho> cabecalhos = jdbcTemplate.query(sqlPedido, new PedidoCabecalhoRowMapper(), pedidoUuid);
        if (cabecalhos.isEmpty()) {
            return Optional.empty();
        }

        PedidoCabecalho cab = cabecalhos.get(0);
        List<ItemDoPedido> itens = buscarItens(pedidoUuid);

        Pedido pedido = Pedido.reconstituir(
                id,
                ClienteId.criar(cab.clienteId().toString()),
                Email.criar(cab.clienteEmail()),
                StatusDoPedido.valueOf(cab.status()),
                itens,
                cab.versao(),
                Instante.de(cab.criadoEm().toInstant()),
                Instante.de(cab.atualizadoEm().toInstant())
        );

        return Optional.of(pedido);
    }

    @Override
    public List<Pedido> buscarPorClienteId(ClienteId clienteId, int pagina, int tamanho) {
        UUID clienteUuid = toUuid(clienteId.getValor());
        int offset = Math.max(0, (pagina - 1) * tamanho);

        String sql = "SELECT id, cliente_id, cliente_email, status, total_valor, total_moeda, versao, criado_em, atualizado_em " +
                "FROM pedidos WHERE cliente_id = ? ORDER BY criado_em DESC LIMIT ? OFFSET ?";

        List<PedidoCabecalho> cabecalhos = jdbcTemplate.query(sql, new PedidoCabecalhoRowMapper(), clienteUuid, tamanho, offset);

        return cabecalhos.stream().map(cab -> {
            List<ItemDoPedido> itens = buscarItens(cab.id());
            return Pedido.reconstituir(
                    PedidoId.criar(cab.id().toString()),
                    clienteId,
                    Email.criar(cab.clienteEmail()),
                    StatusDoPedido.valueOf(cab.status()),
                    itens,
                    cab.versao(),
                    Instante.de(cab.criadoEm().toInstant()),
                    Instante.de(cab.atualizadoEm().toInstant())
            );
        }).toList();
    }

    @Override
    public int contarPorClienteId(ClienteId clienteId) {
        UUID clienteUuid = toUuid(clienteId.getValor());
        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pedidos WHERE cliente_id = ?",
                Integer.class,
                clienteUuid
        );
        return total != null ? total : 0;
    }

    @Override
    @Transactional
    public void salvar(Pedido pedido) {
        UUID pedidoUuid = toUuid(pedido.getId().getValor());
        UUID clienteUuid = toUuid(pedido.getClienteId().getValor());

        String sqlUpsertPedido = "INSERT INTO pedidos (id, cliente_id, cliente_email, status, total_valor, total_moeda, versao, criado_em, atualizado_em) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                "ON CONFLICT (id) DO UPDATE SET " +
                "status = EXCLUDED.status, " +
                "total_valor = EXCLUDED.total_valor, " +
                "total_moeda = EXCLUDED.total_moeda, " +
                "versao = pedidos.versao + 1, " +
                "atualizado_em = EXCLUDED.atualizado_em";

        jdbcTemplate.update(
                sqlUpsertPedido,
                pedidoUuid,
                clienteUuid,
                pedido.getClienteEmail().getValor(),
                pedido.getStatus().name(),
                pedido.total().getValor(),
                pedido.total().getMoeda(),
                pedido.getVersao(),
                Timestamp.from(pedido.getCriadoEm().getValor()),
                Timestamp.from(pedido.getAtualizadoEm().getValor())
        );

        jdbcTemplate.update("DELETE FROM pedido_itens WHERE pedido_id = ?", pedidoUuid);

        String sqlInsertItem = "INSERT INTO pedido_itens (id, pedido_id, sku, quantidade, preco_unitario_valor, preco_unitario_moeda) " +
                "VALUES (?, ?, ?, ?, ?, ?)";

        for (ItemDoPedido item : pedido.getItens()) {
            jdbcTemplate.update(
                    sqlInsertItem,
                    UUID.randomUUID(),
                    pedidoUuid,
                    item.getSku().getValor(),
                    item.getQuantidade().getValor(),
                    item.getPrecoUnitario().getValor(),
                    item.getPrecoUnitario().getMoeda()
            );
        }
    }

    @Override
    public boolean existePorId(PedidoId id) {
        UUID pedidoUuid = toUuid(id.getValor());
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pedidos WHERE id = ?",
                Integer.class,
                pedidoUuid
        );
        return count != null && count > 0;
    }

    @Override
    public boolean existeChaveIdempotencia(String chave) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chaves_idempotencia WHERE chave = ? AND expira_em > ?",
                Integer.class,
                chave,
                Timestamp.from(Instant.now())
        );
        return count != null && count > 0;
    }

    @Override
    public void registrarChaveIdempotencia(String chave, PedidoId pedidoId, long ttlSegundos) {
        UUID pedidoUuid = pedidoId != null ? toUuid(pedidoId.getValor()) : null;
        Instant agora = Instant.now();
        Instant expiraEm = agora.plusSeconds(ttlSegundos);

        String sql = "INSERT INTO chaves_idempotencia (chave, pedido_id, criado_em, expira_em) " +
                "VALUES (?, ?, ?, ?) ON CONFLICT (chave) DO NOTHING";

        jdbcTemplate.update(sql, chave, pedidoUuid, Timestamp.from(agora), Timestamp.from(expiraEm));
    }

    private List<ItemDoPedido> buscarItens(UUID pedidoUuid) {
        String sqlItens = "SELECT sku, quantidade, preco_unitario_valor, preco_unitario_moeda FROM pedido_itens WHERE pedido_id = ?";
        return jdbcTemplate.query(sqlItens, (rs, rowNum) -> ItemDoPedido.criar(
                Sku.criar(rs.getString("sku")),
                Quantidade.criar(rs.getInt("quantidade")),
                Dinheiro.criar(rs.getBigDecimal("preco_unitario_valor"), rs.getString("preco_unitario_moeda"))
        ), pedidoUuid);
    }

    private record PedidoCabecalho(
            UUID id,
            UUID clienteId,
            String clienteEmail,
            String status,
            BigDecimal totalValor,
            String totalMoeda,
            int versao,
            Timestamp criadoEm,
            Timestamp atualizadoEm
    ) {}

    private static class PedidoCabecalhoRowMapper implements RowMapper<PedidoCabecalho> {
        @Override
        public PedidoCabecalho mapRow(ResultSet rs, int rowNum) throws SQLException {
            return new PedidoCabecalho(
                    rs.getObject("id", UUID.class),
                    rs.getObject("cliente_id", UUID.class),
                    rs.getString("cliente_email"),
                    rs.getString("status"),
                    rs.getBigDecimal("total_valor"),
                    rs.getString("total_moeda"),
                    rs.getInt("versao"),
                    rs.getTimestamp("criado_em"),
                    rs.getTimestamp("atualizado_em")
            );
        }
    }
}
