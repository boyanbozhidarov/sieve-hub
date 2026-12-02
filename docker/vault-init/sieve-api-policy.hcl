# api: only the per-client Transit keys (ClientCrypto: create, configure + delete for crypto-shredding,
# encrypt, decrypt). The glob also covers transit/keys/client-<id>/config.
path "transit/keys/client-*" {
  capabilities = ["create", "update", "delete"]
}

path "transit/encrypt/client-*" {
  capabilities = ["update"]
}

path "transit/decrypt/client-*" {
  capabilities = ["update"]
}
