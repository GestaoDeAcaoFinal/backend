# Horários de Brasília e cadastro de corretoras

## Datas de negócio

A criação de ações, atualização de cotações, cadastro de corretoras e compra/venda geram datas em `America/Sao_Paulo`, independentemente do fuso do host. O container backend também define `TZ=America/Sao_Paulo`.

O contrato continua usando `LocalDateTime` serializado sem offset. O frontend interpreta esses valores como horários de Brasília; quando recebe um instante com `Z` ou offset explícito, converte para UTC−3. A mesma regra é usada para exibição e filtros de histórico, inclusive na mudança de dia. Datas sem horário mantêm o dia informado. JWT usa `Instant` e os caches/limitadores continuam com sua semântica original.

Não foi executada migração ou subtração automática de três horas do histórico. Registros antigos não indicam se foram gravados em UTC pelo Docker ou no fuso local pelo IntelliJ, portanto não é seguro converter todos em massa. Novos registros e novas atualizações de cotação passam a usar explicitamente Brasília.

## Requisitos atuais para corretoras

1. Usuário autenticado com papel ADMIN para criar.
2. CNPJ com14 dígitos, com ou sem pontuação, ainda não cadastrado.
3. CEP com8 dígitos, com ou sem hífen, encontrado no ViaCEP e com logradouro/bairro/cidade/UF preenchidos na resposta.
4. CNPJ encontrado na BrasilAPI com razão social preenchida.
5. CNPJ presente no cadastro de intermediários da CVM com situação `EM FUNCIONAMENTO NORMAL`.

O serviço preenche endereço e dados cadastrais automaticamente. Não há conferência entre o CEP informado e o endereço oficial do CNPJ. A validação local de CNPJ é de formato; não inclui cálculo de dígitos verificadores. A situação cadastral retornada pela BrasilAPI é armazenada, mas a exigência de atividade aplicada neste fluxo é a da CVM.

As três integrações precisam responder. CEP/CNPJ não encontrado ou intermediário ausente/inativo são recusas de dados; indisponibilidade do provedor é outra categoria e não permite presumir aprovação. O cache CVM tem TTL24h e precisa de nova consulta quando vence. Nenhuma regra foi relaxada nesta correção e nenhuma API externa nova é necessária.

Um CNPJ de empresa emissora de ações não substitui o da instituição intermediária. Em30/11/2026, o arquivo oficial consultado da CVM continha2354 registros e não incluía os CNPJs07526557000100(Ambev) ou06990590000123(Google Brasil). BrasilAPI retornou200 paraAmbev; a consulta isolada deGoogleBrasil retornou403 e não foi contornada. ViaCEP01001000 e o downloadCVM retornaram200. Essa verificação não cria corretoras nem comprova disponibilidade permanente dos provedores.

Fontes: [CVM — intermediários](https://dados.cvm.gov.br/dataset/intermed-cad), [Ambev](https://ri.ambev.com.br/politica-de-privacidade/), [Google Brasil](https://blog.google/intl/pt-br/novidades/nosso-relatorio-de-transparencia-salarial-de-2025/).
