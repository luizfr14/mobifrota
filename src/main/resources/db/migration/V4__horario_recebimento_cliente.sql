-- V4: horário de recebimento do cliente e aviso de espera na parada da viagem.
-- Cliente sem horário (as duas colunas vazias) recebe a qualquer hora, como antes.
ALTER TABLE cliente ADD COLUMN horario_abertura time without time zone;
ALTER TABLE cliente ADD COLUMN horario_fechamento time without time zone;

-- Preenchido quando o caminhão chega fora do horário do cliente e precisa esperar a abertura.
ALTER TABLE parada_viagem ADD COLUMN aviso_horario varchar(300);
