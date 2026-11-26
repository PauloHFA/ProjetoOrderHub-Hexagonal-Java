package com.orderhub.adapters;

import com.orderhub.adapters.out.notification.EmailNotificador;
import com.orderhub.application.port.out.Notificador.Notificacao;
import com.orderhub.domain.shared.Email;
import com.orderhub.domain.shared.Identificadores.ClienteId;
import com.orderhub.domain.shared.Identificadores.PedidoId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Adaptador Secundário EmailNotificador (ARQ-44)")
class EmailNotificadorTest {

    @Test
    void deveRegistrarELimparNotificacoes() {
        var notificador = new EmailNotificador();
        assertTrue(notificador.getNotificacoesEnviadas().isEmpty());

        var notif1 = new Notificacao(
                "PEDIDO_CRIADO",
                PedidoId.criar("ped-1"),
                ClienteId.criar("cli-1"),
                Email.criar("cliente1@test.com"),
                "Seu pedido foi recebido."
        );
        var notif2 = new Notificacao(
                "PAGAMENTO_APROVADO",
                PedidoId.criar("ped-2"),
                ClienteId.criar("cli-2"),
                Email.criar("cliente2@test.com"),
                "Seu pagamento foi confirmado."
        );

        notificador.notificar(notif1);
        notificador.notificar(notif2);

        assertEquals(2, notificador.getNotificacoesEnviadas().size());
        assertEquals("PEDIDO_CRIADO", notificador.getNotificacoesEnviadas().get(0).tipo());
        assertEquals("cliente1@test.com", notificador.getNotificacoesEnviadas().get(0).clienteEmail().getValor());
        assertEquals("Seu pedido foi recebido.", notificador.getNotificacoesEnviadas().get(0).mensagem());

        notificador.limpar();
        assertTrue(notificador.getNotificacoesEnviadas().isEmpty());
    }
}
