# BedrockConverter (Tagalog)

Plugin para sa Paper/Folia na kusang nagko-convert ng custom items mula sa **Nexo**, **Oraxen**
at **ItemsAdder** papunta sa **Geyser custom item mappings** at **Bedrock resource pack**,
para makita at magamit ng mga Bedrock player ang mga item.

## Paano ito gumagana

1. Binabasa ang listahan ng items ng Nexo/Oraxen/ItemsAdder at ang `custom_model_data` o `item_model` ng bawat isa.
2. Binubuksan ang Java `pack.zip` ng plugin na iyon at hinahanap ang model at texture ng item.
3. Gumagawa ng dalawang file:
   - **Geyser mappings JSON**: nagsasabi kung aling Java item ang katumbas ng aling Bedrock item.
   - **Bedrock .mcpack**: dala ang mga icon ng items.
4. Kinokopya ang dalawa sa `Geyser-Spigot/custom_mappings/` at `Geyser-Spigot/packs/`.
5. Mag-restart ng server para mabasa ni Geyser ang bago.

Auto-convert: tuwing 15 segundo (puwedeng baguhin) tinitingnan kung nagbago ang pack. May hash cache din,
kaya kung walang nagbago, hindi na ito magre-rebuild.

## Paano i-install

1. I-install ang **JDK 21** at **Maven**.
2. Sa folder na may `pom.xml`, i-run ang `mvn package`.
3. Kunin ang `target/BedrockConverter-0.1.0.jar` at ilagay sa `plugins/`.
4. I-start ang server nang isang beses, tapos buksan ang `plugins/BedrockConverter/config.yml`
   at i-check ang `sources.*.pack` paths (lalo na ang ItemsAdder).
5. I-restart ang server.

## Mga command (permission: `bedrockconverter.admin`, op by default)

- `/bconvert status`: tingnan ang huling resulta ng bawat source
- `/bconvert convert [all|nexo|oraxen|itemsadder] [force]`: mano-manong convert (`force` = ulitin kahit walang nagbago)
- `/bconvert reload`: i-reload ang config

## Ano ang kaya na at ano pa ang hindi

| Feature | Status |
|---|---|
| Flat items (generated/handheld) | oo |
| Legacy `custom_model_data` | oo |
| 1.21.4+ `item_model` at `range_dispatch` | oo |
| Animated texture | unang frame lang |
| 3D item models | flat icon lang, may warning sa log |
| Furniture, custom blocks, armor, fonts/glyphs, sounds | wala pa |

## Mahalagang paalala

- Ang `core/` lang ang na-test (may `SelfTest.java`). Ang bahagi na kumakausap sa Paper at sa Nexo/Oraxen/ItemsAdder
  ay na-compile lang laban sa sarili kong stubs at hindi pa na-run sa totoong server.
- Ang mga reflection call at ilang Geyser mapping field ay galing sa alaala ko. Kapag may pumalpak,
  sasabihin ng console kung aling call, at isang linya lang sa `source/*.java` ang aayusin.
- Kailangan lang ng Geyser extension kung nasa proxy o standalone ang Geyser, o kung gusto mo ng furniture.
  Wala pa ito, nasa roadmap.
