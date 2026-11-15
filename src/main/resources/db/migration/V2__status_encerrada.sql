-- V2: permite o status ENCERRADA nas viagens (botão "Encerrar viagem").
-- Bancos criados antes pelo Hibernate (ddl-auto update) ficaram com a regra antiga, sem ENCERRADA,
-- porque o update nunca altera regras CHECK. Em banco novo (V1) a regra já está certa: aqui é recriada igual.
ALTER TABLE solicitacao DROP CONSTRAINT IF EXISTS solicitacao_status_check;
ALTER TABLE solicitacao ADD CONSTRAINT solicitacao_status_check
    CHECK (status IN ('PENDENTE', 'ALOCADA', 'EM_TRANSITO', 'CONCLUIDA', 'CANCELADA', 'ENCERRADA'));