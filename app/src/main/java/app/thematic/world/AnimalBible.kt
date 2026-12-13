package app.thematic.world

import app.thematic.engine.Together

/**
 * The real animals (cats, dogs and the Chill Club and Pocket Pets): who they are in Pocketville.
 *
 * Where they live: the Cat Café regulars practically live at the Boba Café, the Good Boys at the
 * Kickabout Pitch, the Fancy Cats at the Frost Castle, the Smol Dogs at the Tiny Garage, the Chill Club
 * at the Lily Pond, the Park Pals at the Hoops Court, the Big Fluffs at the Little Library and the
 * Pocket Pets on Cozy Street.
 *
 * Name twins (the town news always says which one): two Biscuits (the Captain and the ginger cat),
 * two Baos (the bakery joker and the folded-ear cat), two Clovers, two Sunnys, two Puddings, two Momos,
 * two Embers, two Pips, Waffle and Waffles, and Mochi with Mochi Jr, who borrowed her name.
 */
object AnimalBible {

    val bios: List<Bio> = listOf(

        // ── Cat Café ─────────────────────────────────────────────────────

        Bio(
            id = "catcafe.biscuit",
            role = "Café cat and champion loaf, who keeps the warmest battery warm",
            story = "Biscuit is a ginger tabby who tucks his paws under himself so neatly that he looks exactly like a fresh loaf, and Puff once nearly put a price on him. He's a Boba Café cat by birth and by breakfast, but the warmest battery in Pocketville is the one by the Bunny Bakery's ovens, so every morning he slips across the street and loafs on it beside Latte, keeping it warm for her. Mocha calls it treason, Bao calls it good taste, and Biscuit calls it nothing, because he's asleep. He shares a name with Captain Biscuit, so half the General's 'asleep on duty' notes get delivered to him, and he sleeps on those too.",
            wants = "To find the single warmest spot in Pocketville and never have to pick a side to sit on it.",
            fear = "That one morning the bakery's back door will be shut, and he'll have to choose a side in the breakfast war.",
            quirk = "He turns slowly toward anything warm in a room, like a sunflower with whiskers.",
            home = Place.CAFE, work = Place.BAKERY, hangout = Place.COZY_STREET,
            wake = 10, sleep = 21,
            lines = listOf("Mrrm. It's warm here.", "Not a traitor. Just cold.", "Latte, scoot over. Please.", "Which Biscuit? The ginger one.", "Wake me when it's warmer."),
        ),
        Bio(
            id = "catcafe.socks",
            role = "The Boba Café's head waiter, in the tuxedo he was born in",
            story = "Socks was born in a tuxedo, black jacket, white shirt and four white socks, and he has felt overdressed for every meal since, so he decided to go out to dinner every night. He greets every customer at the Boba Café door, sniffs every cup that leaves the counter and keeps a list in his head of every dish in Pocketville he has ever tasted, which is nearly all of them. Most evenings he dines at Sizzle's cart in Clock Square, on the same corner of the same crate, and Sizzle has promised him a table with his name on it when the diner finally opens. Gran keeps knitting him socks, and he wears them over his own to be polite, which makes eight.",
            wants = "To taste every dish in Pocketville, then sit at a table with his own name on it.",
            fear = "That he looks far fancier than he feels, and one day somebody will notice.",
            quirk = "He sniffs every plate twice and nods once, like a judge at the Pancake Cup.",
            home = Place.CAFE, work = Place.CAFE, hangout = Place.SQUARE,
            wake = 8, sleep = 22,
            lines = listOf("Table for one. The usual.", "What's in that? May I sniff?", "Sizzle! Tonight's special?", "Thank you, Gran. That's eight.", "Pepper says hello. Quietly."),
        ),
        Bio(
            id = "catcafe.patches",
            role = "Calico who knocks things off the top of everything. On purpose.",
            story = "Patches arrived at the Boba Café in the lost-property box and has been sorting the café's property onto the floor ever since. Nothing stays on top of anything when she's around: cups slide off the counter, notices slide off the top of the town noticeboard, and once a whole tray of pearls went rolling down the street, which Taro still calls the best morning of her life. Her partner in crime is Ginger from the clock tower, who sits on whatever's important while Patches pushes it off, and between them nothing on any table in Clock Square is safe. Lately she has been eyeing Zap's Blackout medal on its shelf at Hero HQ, and nobody at the castle seems in any hurry to stop her.",
            wants = "To find out what's on top of the clock tower, and gently push it off.",
            fear = "That one day she'll knock off something that can't be put back together.",
            quirk = "She looks you straight in the eye before she pushes anything off a table.",
            home = Place.CAFE, work = Place.CAFE, hangout = Place.HQ,
            wake = 7, sleep = 22,
            lines = listOf("Oops. On purpose.", "What's up there? Let's see.", "Ginger, you sit. I'll push.", "Taro, catch! Nice catch!", "The floor looked lonely."),
        ),
        Bio(
            id = "catcafe.pepper",
            role = "Shy black cat who out-stares every camera in town",
            story = "Pepper hides from any face that looks at her for longer than a blink, but put a camera in front of her and she'll stare into it without moving for an hour, as if it owes her treats. She spends her days in front of the photo booth at the Pixel Arcade, gazing into the little lens, and the booth has printed four hundred pictures of a pair of yellow eyes in the dark. The night of the Great Blackout, when every light went out and nobody in town could see her at all, was the best night of her life, and she still won't say what she did with it. Her big brother Socks does her talking and she does his noticing, and so far that has been plenty.",
            wants = "To be seen, just once, on purpose, and not hide straight afterwards.",
            fear = "That she's only ever noticed by accident.",
            quirk = "She stares at cameras without blinking, and blinks at people without staring.",
            home = Place.CAFE, work = Place.ARCADE, hangout = Place.HOLLOW,
            wake = 10, sleep = 0,
            lines = listOf("Oh. You saw me.", "I wasn't staring. Much.", "Socks, you say it.", "The dark is nice. And quiet.", "Hello, camera. Treat?"),
        ),

        // ── Good Boys ────────────────────────────────────────────────────

        Bio(
            id = "goodboys.sunny",
            role = "Golden retriever who fetches the town's messages like sticks",
            story = "Sunny was found as a puppy on the Kickabout Pitch, trotting proudly along with a branch three times longer than he was, and nobody has seen him without something in his mouth since. He fetches the balls that fly over the fence onto the court, the scarves that blow off the clock tower and every message in town, which he delivers wagging, beaming and slightly soggy. Tofu says a message should arrive 'a bit damp, not soaking', and he is trying very hard to learn. He shares his name with Sunny the chick, so whenever anyone shouts 'Sunny!' at five in the morning he comes bounding up with a stick, delighted, usually with the chick already sitting on his head.",
            wants = "To bring everyone in Pocketville exactly what they need, before they know they need it.",
            fear = "That one day he'll bring someone something and they won't want it.",
            quirk = "He carries everything like a stick, including letters, sandwiches and once a small, surprised chick.",
            home = Place.PITCH, work = Place.PITCH, hangout = Place.POND,
            wake = 6, sleep = 21,
            lines = listOf("Got it! For you! Here!", "Is this yours? It's yours now.", "Sunny, hold on! Wheee!", "It's only a bit soggy!", "Good morning! Good everything!"),
        ),
        Bio(
            id = "goodboys.blue",
            role = "Husky who argues with bedtime and howls at the moon",
            story = "Blue came down from a snowy sled-dog yard in the far north with his brother Marshmallow, where nights were for running, and he has never forgiven Pocketville for going to bed at nine. Every evening he answers back to every clock that chimes, and every night Pip tries to herd him home and loses. Around eleven he climbs the bank above the Hollow and howls at the round dark shape in the sky, and the first night he did it, Boo floated out and glowed so brightly she lit up half the woods, because at last somebody had looked up with her and said 'Aooooh!', which is very nearly 'Oh!' Cocoa now has two visitors outside his window, and he would like it noted that one of them is extremely loud.",
            wants = "To stay up one whole night, just once, without anyone saying 'bed'.",
            fear = "That he's too loud and too wide awake for a town that goes to bed at nine.",
            quirk = "He answers back to every clock that chimes, and the clock tower has started to sound tired.",
            home = Place.PITCH, work = Place.PITCH, hangout = Place.HOLLOW,
            wake = 8, sleep = 0,
            lines = listOf("Bed? BED? It's barely dark!", "Aoooo! Boo! The moon!", "Pip, I'm NOT tired. *yawn*", "Says who? Says WHO?", "One more run. One more!"),
        ),
        Bio(
            id = "goodboys.pip",
            role = "Border collie who herds the whole town into neat rows",
            story = "Pip can't see a mess without quietly fixing it: the icons in the app garden, the queue at the Boba Café, the ducks on the Lily Pond and, every afternoon, the whole of Dino Daycare, which he herds into lines so Rosie can count heads in one go. He asks why everything is where it is, and if nobody knows, he moves it somewhere better. He shares his name with Pip the dino, so when Astro shouts 'Pip, the compass!' two Pips come running, and only one of them is any good with a compass, and it isn't the collie. The one thing he has never managed to herd is his packmate Blue, who goes to bed when the moon says so and not a minute before.",
            wants = "For everyone in Pocketville to be exactly where they should be, just for one minute.",
            fear = "That some things, and some dogs, will never stay in a line, and he'll have to let them go.",
            quirk = "He crouches low and stares at anything out of place, including crooked pictures.",
            home = Place.PITCH, work = Place.DAYCARE, hangout = Place.OBSERVATORY,
            wake = 6, sleep = 21,
            lines = listOf("Line up! Neat rows! Thanks!", "Why is that there? Hmm.", "Blue. Bed. Now. Please.", "Rosie, all here! Counted!", "Which Pip? The fluffy one."),
        ),
        Bio(
            id = "goodboys.marshmallow",
            role = "Samoyed who smiles at everyone and sheds on everything",
            story = "Marshmallow is a big white cloud of a dog with a smile that turns up at both ends, and wherever he goes, a little of him stays behind. There is Marshmallow fluff in Brick's walls, in the birds' nests along Cozy Street and, to Lumi's horror, frozen into the frost on the clock face. Every Thursday Gran brushes him at the Little Library and spins what comes off into yarn, so half the scarves in Pocketville are partly Marshmallow, and he loves sniffing people to find out which. When he plays in goal for Kickabout FC he fills half of it on his own, the strikers say that isn't fair, and he wags so hard that the other half fills up too.",
            wants = "To give a hug that nobody has to brush off afterwards.",
            fear = "That he leaves a mess wherever he goes, and that's all anyone will remember.",
            quirk = "He sheds more when he's happy, so you can tell how much he likes you by looking at your jumper.",
            home = Place.PITCH, work = Place.PITCH, hangout = Place.LIBRARY,
            wake = 7, sleep = 21,
            lines = listOf("Hug? Hug! Oops. Fluff.", "Is that my fluff? It is!", "Blue! Race you! Wheee!", "Brush day? BRUSH DAY!", "Everything's better fluffy."),
        ),

        // ── Fancy Cats ───────────────────────────────────────────────────

        Bio(
            id = "fancycats.pearl",
            role = "Persian of the Frost Castle, who naps on the clock's hour hand",
            story = "Pearl arrived at the Frost Castle in a velvet hatbox addressed to nobody, with her sister Cloud squashed underneath her, and she has behaved like visiting royalty ever since. Nobody disturbs her before noon; it isn't a rule anyone wrote down, just a fact everyone learned. In the afternoons she naps on the clock tower's hour hand, because the minute hand, she says, is for cats in a hurry, and since the minute hand belongs to Sesame, the two of them have been politely furious with each other for a year. Taro once shouted 'Extra pearls!' across the café, and Pearl woke up, came all the way down the tower and sat on the counter waiting, and nobody had the heart to explain.",
            wants = "To be woken, just once, by something worth waking up for.",
            fear = "That under all the fluff she's just a small cat who would like to be held, and someone might find out.",
            quirk = "She sleeps with one paw over her eyes, like a lady with a headache.",
            home = Place.CASTLE, work = Place.SQUARE, hangout = Place.CAFE,
            wake = 12, sleep = 22,
            lines = listOf("Before noon? Absolutely not.", "The hour hand. For a lady.", "Sesame, darling. You're ticking.", "Miso. Indoor voice. Please.", "Wake me for cream. Only cream."),
        ),
        Bio(
            id = "fancycats.miso",
            role = "Siamese with something to say about every message in town",
            story = "Miso has an opinion about every message in Pocketville, and he shares it at the top of his voice before the envelope is even open: who it's from, what it says and whether it's spelled right. He calls the General's radio show every morning to argue about the weather, and the General, who would never admit it, has started leaving a gap for him. He and Mocha are in a race to be first with every bit of news in town, so the café queue now hears everything twice, once whispered and once yowled. His little sister Bao is the quietest cat in the castle and he talks for both of them, though lately he has noticed that she might like a turn.",
            wants = "For someone to trust him with a secret, and to manage to keep it.",
            fear = "That everyone hears him and nobody is really listening.",
            quirk = "He narrates what everyone around him is doing, out loud, while they're doing it.",
            home = Place.CASTLE, work = Place.STUDIO, hangout = Place.SQUARE,
            wake = 6, sleep = 22,
            lines = listOf("MRAOW! Did you hear? I did!", "Who's it from? Open it!", "Mocha, I said it FIRST.", "General, the weather's WRONG.", "Opinion! I have one! Several!"),
        ),
        Bio(
            id = "fancycats.cloud",
            role = "Ragdoll who goes floppy in any lap, the castle's softest hug",
            story = "Cloud goes completely floppy the moment anyone picks her up, like a scarf with a purr in it, and she won't be put down until she has decided it's time. She came to the Frost Castle squashed under her big sister Pearl in a velvet hatbox, and she grew up believing that being close to someone is the warmest thing there is. Every morning she walks to the Bear Cabin and drapes herself across Snow, who has been cold his whole life and has never felt as warm as he does with a ragdoll round his shoulders. Little Bao hides behind her whenever the castle gets loud, and Cloud simply spreads out a bit wider.",
            wants = "For nobody in Pocketville to be cold and lonely on the same night.",
            fear = "That she's so easy to hold that people forget to ask if she'd like to be.",
            quirk = "She goes floppy mid-step, mid-sentence and once halfway down the castle stairs.",
            home = Place.CASTLE, work = Place.CABIN, hangout = Place.COZY_STREET,
            wake = 8, sleep = 21,
            lines = listOf("Pick me up? Flop.", "Snow, you're cold. Hold still.", "Oh! A lap! Mine now.", "Everyone needs a hug. You too.", "Flop. Sorry. Comfy."),
        ),
        Bio(
            id = "fancycats.bao",
            role = "Shy Scottish fold who hides behind the signal-tower bars",
            story = "Bao folds her ears flat and tucks herself behind the bars on top of the Star Studio's signal tower, the one place in town where the wind is louder than anybody talking. The General found her behind bar three on his Morning Inspection, looked at her for a long moment, then saluted and marched on, and she has felt safe up there ever since. She shares her name with the joker from the Bunny Bakery, so she gets his fan mail, his prank complaints and once a very rude bun shaped like a coffee cup, which she ate in small, polite bites. Since then Bao the bunny has folded her a tiny bun with folded-down ears every morning, which is the gentlest joke he has ever made.",
            wants = "To sign her name on something without anyone asking 'which one?'",
            fear = "That she'll always be 'the other Bao'.",
            quirk = "She folds her ears flatter when she's happy, so pleased and scared look exactly the same.",
            home = Place.CASTLE, work = Place.STUDIO, hangout = Place.BAKERY,
            wake = 8, sleep = 21,
            lines = listOf("Oh. Um. The other Bao.", "Not that Bao. Sorry.", "It's windy up here. Nice.", "Miso... maybe a bit quieter?", "A folded bun? For me?"),
        ),

        // ── Smol Dogs ────────────────────────────────────────────────────

        Bio(
            id = "smoldogs.waffles",
            role = "Pug with the loudest snore in Pocketville",
            story = "Waffles snores in three notes, low, middle and a little whistle at the end, and Beats says the middle one is a perfect C. He naps on the warm ledge of the clock tower every afternoon, and he rattles the minute hand so much that Sesame can no longer tell whether it's the bell or him that wakes her on the hour. He entered the Nap-Off last year and was disqualified within ten minutes for snoring so loudly that the judges woke up. He shares a breakfast name with Waffle from the Build Yard, so every order meant for her pancakes ends up delivered to a pug, and Waffle has given up and simply makes two stacks.",
            wants = "To win the Nap-Off without waking anybody up, especially the judges.",
            fear = "That his snoring keeps everybody awake and they're all too kind to say.",
            quirk = "He falls asleep the moment his chin touches anything, including your foot.",
            home = Place.GARAGE, work = Place.SQUARE, hangout = Place.BUILD_YARD,
            wake = 10, sleep = 20,
            lines = listOf("Snrrk. Wha? Pancakes?", "I wasn't snoring. I was humming.", "Waffle! Any burnt ones?", "Nap-Off? Born ready. Zzz.", "Mmf. Five more pancakes."),
        ),
        Bio(
            id = "smoldogs.bean",
            role = "French bulldog whose ears catch every bar of signal",
            story = "Bean has ears like two satellite dishes, and she turns them toward the Wi-Fi the way flowers turn toward the sun. Wherever she stands the signal is best, so Pip the dino follows her everywhere with a licked finger in the air, and the little ones at the daycare use her as a climbing frame with free Wi-Fi. On her very first day in Pocketville she heard someone at the Buna House say 'beans' and raced over, sure she was being called; it was only Selam roasting coffee, but she stayed for all three rounds and has come back every afternoon since. She is her cousin Waffles's alarm clock, his pillow and, when he snores, his volume button.",
            wants = "To be picked first for something that has nothing to do with her ears.",
            fear = "That she's only wanted for her signal, and one day the Wi-Fi will manage fine without her.",
            quirk = "Her ears swivel toward the strongest signal mid-sentence, and the rest of her follows.",
            home = Place.GARAGE, work = Place.DAYCARE, hangout = Place.BUNA_HOUSE,
            wake = 7, sleep = 21,
            lines = listOf("Did someone say BEAN?", "Four bars here! Come stand!", "Pip, my ear's not a tower!", "Chase me! Chase me! Again!", "Popcorn? For me? Selam!"),
        ),
        Bio(
            id = "smoldogs.pompom",
            role = "Pomeranian who yaps at every message. Every single one.",
            story = "Pom Pom is a ball of orange fluff the size of a teacup with the voice of a fire bell, and she announces every message, doorbell and falling leaf in Pocketville as if it were the end of the world. She rides on Beep's dashboard on the morning post round and yaps along with his horn at every house, and Beep is convinced they're a duet. Her great rival is Sunny the chick, because there is only one five o'clock each morning and they both want to be the one who wakes the town, which Momo at the bakery considers twice as bad. When she's tired she climbs onto her best friend Frank's back and steers him home by yapping 'left!' and 'right!'",
            wants = "To be the town's official alarm, with a little badge that says so.",
            fear = "That she's so small that loud is the only way anyone will look down far enough to see her.",
            quirk = "She spins round three times before every yap, as a warm-up.",
            home = Place.GARAGE, work = Place.GARAGE, hangout = Place.POND,
            wake = 5, sleep = 21,
            lines = listOf("Yap! Message! YAP YAP!", "Sunny, I was up FIRST.", "Beep! Honk! I'll yap! Duet!", "Who's there? WHO'S THERE?", "I'm not small. I'm LOUD."),
        ),
        Bio(
            id = "smoldogs.frank",
            role = "Dachshund explorer and the Build Yard's unit of length",
            story = "Frank is so long that by the time his tail arrives anywhere, his nose has already lost interest and moved on. Brick discovered that he is exactly a brick and a half long, so the Build Yard now measures everything in Franks: the Big Battery is nine Franks tall, the fence between the pitch and the court is forty, and the snail ramp at the library is one Frank exactly. He sniffs into every pipe, burrow and drawer in town and asks 'why is it square?' about almost everything, and Brick has started answering before he asks. He's proud to be a unit, but some days he wonders whether anyone would call him over if they didn't need something measured.",
            wants = "To find a tunnel so long that even he comes out the other end surprised.",
            fear = "That he's only useful for measuring things.",
            quirk = "He stops halfway through every doorway to look around, so he's always both in and out.",
            home = Place.GARAGE, work = Place.BUILD_YARD, hangout = Place.WOODS,
            wake = 7, sleep = 21,
            lines = listOf("Ooh, what's down there?", "That's two Franks. Roughly.", "Brick, why is it square?", "Wait, my tail's still coming.", "Pom Pom, left or right?"),
        ),

        // ── Chill Club ───────────────────────────────────────────────────

        Bio(
            id = "chillclub.momo",
            role = "Capybara of the Lily Pond, who has never once hurried",
            story = "Momo has never hurried in his life, and he says that's why he has never missed anything. Every morning he settles into the warm end of the Lily Pond with his eyes half shut, and before long a frog is sitting on his head, a duck is sitting on the frog and his little brother Mochi Jr is leaning on his side, and Momo says that's what he's for. Every afternoon he walks to the Buna House at his own speed and stays for all three rounds, the only guest who has never once asked how long it takes. Since he entered the Nap-Off, the judges have had to write 'Momo' on the scoreboard twice, and the other Momo, the bakery's dough-whisperer, has not found it nearly as relaxing as he has.",
            wants = "For everyone he loves to sit down in the same place at the same time, just once.",
            fear = "That one day something will really need him to hurry, and he won't know how.",
            quirk = "He lets anything sit on his head and never checks what it is.",
            home = Place.POND, work = Place.POND, hangout = Place.BUNA_HOUSE,
            wake = 10, sleep = 20,
            lines = listOf("No rush. There's never a rush.", "Sit. Everyone sits on me.", "Which Momo? The wet one.", "Third cup? Lovely. Slowly.", "Mochi Jr? Still there? Good."),
        ),
        Bio(
            id = "chillclub.ember",
            role = "Red panda who climbs every tall thing in town for the view",
            story = "Ember has never met a tall thing she didn't want to sit on top of. Every sunrise she's at the very top of the Star Studio's signal tower, tail wrapped round bar four, watching Pocketville turn gold, and when the General marches up for Morning Inspection he finds her there, stands very straight beside her and salutes the sunrise. From a distance she looks a lot like Ember from the Fox Den, red and bushy-tailed, so people keep congratulating her on winning races she has never even heard of. She tells them the view is better when you get there slowly, and a few of them have started to believe her.",
            wants = "To find the highest place in Pocketville and eat a snack on top of it.",
            fear = "That one day she'll climb so high there'll be nobody down below to wave to.",
            quirk = "She waves her tail from the top of things so her friends know where she is.",
            home = Place.POND, work = Place.STUDIO, hangout = Place.OBSERVATORY,
            wake = 5, sleep = 20,
            lines = listOf("Ooh. What's the view like?", "Higher! Just one more bar.", "General! Sunrise! Salute!", "Not that Ember. The slow one.", "Wave if you can see me!"),
        ),
        Bio(
            id = "chillclub.shelly",
            role = "Otter who holds paws with whoever sits beside her",
            story = "Shelly floated into the Lily Pond one spring holding paws with nobody, and she decided then and there that it would never happen to anyone else. She holds paws with whoever sits next to her so they won't drift apart, and she has held a frog, a teacup and, for one whole afternoon, a very patient Momo. She keeps a smooth grey stone in the pocket of fur under her arm, her favourite thing in the world, and the day she met Pebble the penguin she told him he was her second-favourite pebble, which he found confusing and secretly lovely. Lily lets Moss explore the pond on one condition: that he holds Shelly's paw.",
            wants = "For nobody in Pocketville to drift off on their own.",
            fear = "That she'll let go for one second and someone will float away.",
            quirk = "She checks her favourite stone is still in her pocket every time she says hello.",
            home = Place.POND, work = Place.POND, hangout = Place.ICE_RINK,
            wake = 7, sleep = 21,
            lines = listOf("Paw? Hold my paw.", "There. Now we won't drift.", "Pebble! My second favourite!", "Moss, paw please. Thank you.", "Still got my stone. Good."),
        ),
        Bio(
            id = "chillclub.mochijr",
            role = "Baby capybara, always exactly one step behind Momo",
            story = "Mochi Jr is the smallest capybara in Pocketville, and he goes everywhere exactly one step behind his big brother Momo, close enough to lean on. When he arrived at the pond, Mochi from the clock tower took one look at him and said he was the roundest, softest mochi she had ever seen, and since she'd had the name first, she let him borrow it on condition that he add the 'Jr'. Now she climbs down from the Big Battery every evening to count the bars to him like a bedtime story, and he listens so hard that he forgets to be shy. He has plenty to say, but most of it he says to the back of Momo's head, which is very good at listening.",
            wants = "To walk one step in front of Momo, just once, and see what it's like.",
            fear = "That if he steps out from behind Momo, everyone will look at him at once.",
            quirk = "He hums so quietly that only Momo can hear it, through his back.",
            home = Place.POND, work = Place.POND, hangout = Place.SQUARE,
            wake = 9, sleep = 20,
            lines = listOf("Oh... hi. I'm behind Momo.", "Momo? Momo. Okay. Good.", "Mochi, count it again?", "Junior. Mochi Junior. Hi.", "I said hello. Did you hear?"),
        ),

        // ── Park Pals ────────────────────────────────────────────────────

        Bio(
            id = "parkpals.yuzu",
            role = "Shiba with the town's most famous side-eye, never photographed",
            story = "Yuzu has the most famous side-eye in Pocketville, and nobody has a single picture of it. The moment a camera comes out she turns round and sits with her back to it, which is why Streamz's channel is full of the back of a very fluffy orange head and a chat begging for her face. She spends every practice on the end of Coach's bench at the Hoops Court, and the two of them watch in deep, comfortable grumpiness, saying 'Hmph' at exactly the same moments. She grumbles at the Park Pals all day long, but if anybody else grumbles at them, she is suddenly right there, side-eyeing.",
            wants = "To be left alone by everybody except the three dogs she grumbles at.",
            fear = "That one day she'll wag her tail in public and someone will have it on camera forever.",
            quirk = "She turns her back on anything that clicks.",
            home = Place.COURT, work = Place.COURT, hangout = Place.WOODS,
            wake = 7, sleep = 21,
            lines = listOf("No. No photos. No.", "Hmph.", "Streamz. Put it. Down.", "Coach. Same. Hmph.", "Not wagging. It's windy."),
        ),
        Bio(
            id = "parkpals.toast",
            role = "Corgi with teaspoon legs, allowed on both sides of the park",
            story = "Toast has legs about the length of a teaspoon and more bounce than a basketball, and he spends every Saturday morning running back and forth across the line between the pitch and the court. When Skipper wrote the Park Treaty, everybody argued about every clause except one: 'Toast may go wherever the ball goes.' He belly-slides beside Rocket after every goal, and Streamz says the two of them are the best clip of the week, every week. Whenever Lumi tells Timber that the clock is 'frost, not toast', Toast comes running to find out what he's done wrong, and he would honestly like somebody to tell him.",
            wants = "To catch a ball before it lands, just once, with everyone watching.",
            fear = "That his legs are too short for the games he loves most.",
            quirk = "He bounces on the spot when he's happy, which is nearly always.",
            home = Place.COURT, work = Place.PITCH, hangout = Place.DAYCARE,
            wake = 7, sleep = 21,
            lines = listOf("Ball? BALL! Where?!", "Both sides! I'm allowed!", "Rocket! Slide! Wheee!", "Did someone say toast?", "Yuzu, fetch? No? Okay!"),
        ),
        Bio(
            id = "parkpals.scout",
            role = "Beagle who runs Pocketville's lost-and-found, nose first",
            story = "Scout walks through town with his nose a whisker off the ground, and he can tell you who passed that way, what they had for breakfast and whether they were late. He runs the lost-and-found from a basket at Hero HQ, and Captain Biscuit says he's the only member of the team who has never needed a nap to solve a case, which Scout takes as the highest praise there is. His biggest case is Moss's little brass key, the one that fits no lock in town; he has sniffed four hundred and twelve keyholes so far and refuses to give up. The trouble is that once his nose is on a trail his ears stop working, and he has walked into the Lily Pond twice.",
            wants = "To find the lock that Moss's key opens.",
            fear = "That some things are lost for good, and his nose won't be enough.",
            quirk = "He sniffs your shoes before he says hello, and remembers them forever.",
            home = Place.COURT, work = Place.HQ, hangout = Place.POND,
            wake = 6, sleep = 21,
            lines = listOf("Sniff... sniff... aha!", "You had porridge. Right?", "Moss! Keyhole four-one-three!", "Lost something? I'm on it.", "Wait. New smell. Hold on."),
        ),
        Bio(
            id = "parkpals.daisy",
            role = "Cavalier who believes every lap in town is saved for her",
            story = "Daisy believes that every lap in Pocketville is a seat that's been kept warm for her, and so far she has been right about every one except Coach's. She spends her mornings on Gran's lap at the Little Library while the needles click, and her afternoons on Yonas's lap at story time, where the two of them usually fall asleep at the same sentence. She is the gentlest dog in town and will share anything except Gran's lap, which Earl Grey also believes is his, so the two of them now sit on it in strict shifts. Whenever Mossy tells Bubbles that 'your daisy says hi', Daisy says hi back, just in case.",
            wants = "To sit on Coach's lap, just once, and see if he smiles.",
            fear = "That one day every lap will be taken and she'll have to sit on the floor.",
            quirk = "She turns round three times on every lap before she settles, even a stranger's.",
            home = Place.COURT, work = Place.LIBRARY, hangout = Place.COZY_STREET,
            wake = 8, sleep = 20,
            lines = listOf("Lap? Is this lap free?", "Gran, I warmed your knee.", "Earl Grey. My shift.", "Hi, Mossy! Oh. The flower.", "Snuggle first. Talk later."),
        ),

        // ── Big Fluffs ───────────────────────────────────────────────────

        Bio(
            id = "bigfluffs.moose",
            role = "Maine Coon the size of a cushion, lovingly in everyone's way",
            story = "Moose is the biggest cat in Pocketville, about the size of a sofa cushion and twice as soft, and wherever you need to be, he is already lying across it. He has slept on the exact shelf of the Little Library you were looking for, on the top of the snail ramp and once across the whole free-throw line at the Hoops Court. Sol from the daycare, who worries he's too big and clumsy for anything, follows Moose around to learn how to be large and careful at the same time, and Moose teaches him by moving very, very slowly. He never means to be in the way; he just wants to be near people, and people are always somewhere.",
            wants = "To be close to everyone without being in anybody's way.",
            fear = "That people step round him because they have to, not because they'd like him there.",
            quirk = "He says sorry by flopping over, which takes up even more room.",
            home = Place.LIBRARY, work = Place.LIBRARY, hangout = Place.DAYCARE,
            wake = 8, sleep = 21,
            lines = listOf("Oh. Am I in the way? Sorry.", "Mrrp. Big hug. Very big.", "Sol, slowly. Like me.", "I'll move. In a minute.", "Room for one more? Always."),
        ),
        Bio(
            id = "bigfluffs.earlgrey",
            role = "Unimpressed shorthair and the only one at every meeting",
            story = "Earl Grey is a round grey cat with the face of someone who has been brought the wrong tea, and he wears it all the time, even asleep. Every hour, on the hour, he crosses Clock Square to the tiny office at the bottom of the clock tower and takes his seat at Boss's meeting, the only one who ever comes, and listens to the whole agenda with his eyes half closed. Boss says he's the most serious business partner he has ever had, and Earl Grey has never once corrected him. In the afternoons he sits on Gran's lap at the Buna House, in strict shifts with Daisy, and insists he's only there because it's warm.",
            wants = "For nobody to ever find out how much he likes them.",
            fear = "That somebody will catch him purring.",
            quirk = "He purrs only when he's sure nobody is listening, and stops the moment anyone turns round.",
            home = Place.LIBRARY, work = Place.SQUARE, hangout = Place.BUNA_HOUSE,
            wake = 7, sleep = 22,
            lines = listOf("Hmph. Unimpressed.", "Boss. Item one. Go on.", "I'm not purring. That's you.", "Daisy. It's my shift.", "Fine. One stroke. Only one."),
        ),
        Bio(
            id = "bigfluffs.noodle",
            role = "Hairless sphynx with no fur and all the feelings",
            story = "Noodle has no fur at all, which means she feels everything: every draught, every warm mug, every sad face on the other side of a room. She owns seven jumpers, all knitted by Gran, one for each day of the week, and on Sundays she wears two. She asks people how they really are, gently and directly, which makes a few of them cry and most of them feel better, and on cold nights her big brother Moose lies on top of her like the fur coat she never had. She spends her days beside the bakery ovens with her cheek pressed to the warm bricks, and she and Sandy have a long-running disagreement about whose turn it is on the warmest stone of the clock tower.",
            wants = "To know how everyone in town is really feeling, and to help, if she can.",
            fear = "That every feeling shows on her face, and one day someone will laugh at it.",
            quirk = "She presses her cheek to anything warm and says 'Ahh' like it's a hot bath.",
            home = Place.LIBRARY, work = Place.BAKERY, hangout = Place.ARCADE,
            wake = 9, sleep = 21,
            lines = listOf("Ooh. Warm. Ahhh.", "How are you? Really, though?", "Brr. Is that a draught?", "Gran, it's a two-jumper day.", "Moose, lie on me? Thanks."),
        ),
        Bio(
            id = "bigfluffs.ziggy",
            role = "Bengal who zooms through town at three in the morning",
            story = "Ziggy is spotted like a tiny leopard and powered by something nobody has ever found the switch for. At three every morning she zooms: through the Little Library, up the bookshelves, across the rooftops of Clock Square and back again, while the Midnight Mews tuck their tails in and Earl Grey files another complaint with Boss. Nova is the fastest thing in town by day and Ziggy has declared herself the fastest by night, so once a week at five in the morning, when Nova is just up and Ziggy should be in bed, they race round the square and argue about the result until lunch. Then she sleeps the morning away in a spotted heap on top of Moose, because zooming at three in the morning is more fun when someone's there at the end of it.",
            wants = "To beat Nova by so much that Nova can't argue about it.",
            fear = "That if she ever sits still at three in the morning, she'll notice that everyone else is asleep.",
            quirk = "Her tail puffs up to twice its size right before she zooms, which is the only warning anyone gets.",
            home = Place.LIBRARY, work = Place.ARCADE, hangout = Place.HQ,
            wake = 12, sleep = 5,
            lines = listOf("ZOOM! Did you see? ZOOM!", "Nova! Five o'clock! Race!", "Three o'clock! Zoomies!", "Moose, you're my bed now.", "Sit still? What's that?"),
        ),

        // ── Pocket Pets ──────────────────────────────────────────────────

        Bio(
            id = "pocketpets.peanut",
            role = "Hamster who runs laps on the Big Battery to charge the town",
            story = "Peanut is a golden hamster with the energy of a thunderstorm and the attention span of a sneeze. Brick built a little running wheel into the side of the Big Battery for him, and Peanut runs in it from breakfast to bedtime, charging the town one tiny lap at a time, while Mochi counts every percent out loud and cheers. Every hour Coach shouts 'One more lap!' across town, and Peanut is the only one who has ever actually done one, every single time, which is the closest Coach has come to smiling in years. The trouble is that Byte nibbles the percentage out as fast as he runs it in, and he has started to wonder whether he'll ever get ahead.",
            wants = "To fill the Big Battery to a hundred percent, just once, before anyone nibbles it.",
            fear = "That if he ever stops running, everything will run out.",
            quirk = "He runs on the spot while he talks, even at dinner.",
            home = Place.COZY_STREET, work = Place.SQUARE, hangout = Place.COURT,
            wake = 6, sleep = 21,
            lines = listOf("One more lap! And one more!", "Mochi, what's it at? GO!", "Byte! I JUST ran that!", "Coach! Lap done! Another?", "Running! Talking! Both!"),
        ),
        Bio(
            id = "pocketpets.snowball",
            role = "Dwarf hamster who stuffs her cheeks, then naps it off",
            story = "Snowball is a white dwarf hamster about the size of a dumpling, and her days go like this: she fills both cheeks with everything good in Pocketville, then has a long nap to think about it. She is the Bunny Bakery's most loyal customer, and she was the first in town to stuff two of Latte's tiny cinnamon rolls into her cheeks and ask, very muffled, 'Who made these?', which Latte has written on a card and kept. Her little brother Peanut has more energy than the whole of Cozy Street, and she loves him dearly from a comfortable distance, usually asleep in the middle of his wheel. She always keeps one snack in her cheek for later, and later is usually a nap by the Bear Cabin stove.",
            wants = "To find one snack too big for her cheeks, and to try anyway.",
            fear = "That she'll sleep through something lovely and nobody will think to wake her.",
            quirk = "She talks with her cheeks full, so most of what she says comes out as 'Mmf'.",
            home = Place.COZY_STREET, work = Place.BAKERY, hangout = Place.CABIN,
            wake = 10, sleep = 20,
            lines = listOf("Mmf. Mmmf? Mmf!", "Who made these? Mmf.", "Peanut, slow down. Zzz.", "One for now. Six for later.", "Nap first. Then snack. Then nap."),
        ),
        Bio(
            id = "pocketpets.clover",
            role = "Lop bunny who only hops when nobody's looking",
            story = "Clover is a lop-eared bunny whose ears hang down like two curtains, and he hides behind them the way other people hide behind doors. He only hops when he's certain nobody is watching, so most of Pocketville has never seen him move; they just notice he's somewhere else. He met Clover from the Fox Den when they both hid behind the same app icon at the Spring Fair, and the two Clovers have been quietly delighted with each other ever since, though their letters keep getting swapped and he now has a drawer full of fox stories he's too polite to give back. His big sister Pudding talks to everyone, which means he never has to, and he loves her for it, though sometimes he wishes she'd leave him one hello of his own.",
            wants = "To say hello to someone first, before they say it to him.",
            fear = "That if he stops hiding, he'll find out nobody was looking for him.",
            quirk = "He lifts one ear when he's listening and drops it when he's decided he likes you.",
            home = Place.COZY_STREET, work = Place.LIBRARY, hangout = Place.WOODS,
            wake = 7, sleep = 20,
            lines = listOf("Oh! I wasn't hopping.", "Um. Hello. You first.", "Clover? It's me. Clover.", "Pudding, you say it.", "Is anyone looking? No? Hop."),
        ),
        Bio(
            id = "pocketpets.pudding",
            role = "Lop bunny who can smell good news, and Sir Pudding's biggest fan",
            story = "Pudding is a white lop bunny who wiggles her nose at every message that arrives, as if she can smell whether it's good news, and she's nearly always right. Ever since she came to Cozy Street, people have stopped her in the lane to thank her for carrying the first lantern down the clock tower on the night of the Great Blackout, and every single time she says, 'Oh, that was Sir Pudding!' and points them toward the castle. She has sent so many thank-yous his way that the little knight now goes pink whenever he hears his own name, and she counts that as a very good start. In the afternoons she carries the popcorn round at the Buna House for Selam, saving a cushion for everybody and never quite noticing that nobody saves one for her.",
            wants = "For the whole town to say thank you to Sir Pudding, out loud, all at once.",
            fear = "That she's so busy passing kindness along that she forgets to keep a little for herself.",
            quirk = "Her nose wiggles faster the better the news, and on birthdays it's a blur.",
            home = Place.COZY_STREET, work = Place.BUNA_HOUSE, hangout = Place.CASTLE,
            wake = 6, sleep = 20,
            lines = listOf("Ooh, a message! Sniff sniff.", "That was Sir Pudding! Not me!", "Clover says hello. He does!", "Good news. I can smell it.", "Come in! There's a cushion!"),
        ),
    )

    val bonds: List<Bond> = listOf(

        // ═════════════ Inside the packs ═════════════

        // Cat Café
        Bond(
            "catcafe.socks", "catcafe.pepper", Tie.FAMILY,
            "Brother and sister from the same litter, one in a tuxedo and one all in black. Socks does the talking for both of them, and Pepper does the noticing.",
            listOf(
                Scene(Together.CHAT, "Socks orders for Pepper. She blinks once. Exactly right."),
                Scene(Together.HUG, "The café gets loud. Pepper tucks herself under Socks's chin."),
                Scene(Together.COOK, "Socks tastes the soup, Pepper watches. They both nod."),
            ),
        ),
        Bond(
            "catcafe.biscuit", "catcafe.socks", Tie.BEST_FRIENDS,
            "The two oldest regulars at the Boba Café. Socks wakes Biscuit for every meal, and Biscuit keeps Socks's chair warm while he's out to dinner.",
            listOf(
                Scene(Together.NAP, "Biscuit the cat warms Socks's chair. Socks sits on half of it."),
                Scene(Together.CHAT, "Socks describes his dinner, course by course. Biscuit the cat dozes off at the soup."),
                Scene(Together.COFFEE, "Socks and Biscuit the cat share a saucer of warm milk at the counter."),
            ),
        ),
        Bond(
            "catcafe.biscuit", "catcafe.patches", Tie.RIVALS,
            "Patches has tried to push Biscuit off the café counter every day for two years. He's too heavy, too sleepy and too warm, and the score is roughly seven hundred to nil.",
            listOf(
                Scene(Together.SCUFFLE, "Patches pushes Biscuit the cat. He doesn't budge. Fur flies anyway!"),
                Scene(Together.CHAT, "Patches stares at Biscuit the cat. He stares back. Then naps."),
                Scene(Together.TAG, "Patches swats Biscuit the cat on the tail and bolts. He chases her two whole steps."),
            ),
        ),

        // Good Boys
        Bond(
            "goodboys.blue", "goodboys.marshmallow", Tie.FAMILY,
            "Brothers from a snowy sled-dog yard in the far north. Blue always runs ahead and Marshmallow always runs beside, and they still sleep back to back the way they did in the snow.",
            listOf(
                Scene(Together.TAG, "Blue and Marshmallow race the length of the pitch. Fluff everywhere."),
                Scene(Together.NAP, "Blue and Marshmallow sleep back to back, just like home."),
                Scene(Together.HUG, "Marshmallow hugs Blue after a bad bedtime. Blue says he's fine. He isn't."),
            ),
        ),
        Bond(
            "goodboys.sunny", "goodboys.pip", Tie.BEST_FRIENDS,
            "Sunny fetches everything in town and Pip puts it all back where it belongs, so between them nothing in Pocketville stays lost for long.",
            listOf(
                Scene(Together.HIGHFIVE, "Sunny the dog fetches a lost scarf. Pip the collie finds its owner. Paw five!"),
                Scene(Together.CHAT, "Pip the collie asks Sunny where he found that. Sunny forgets. It's a stick now."),
                Scene(Together.FOOTBALL, "Sunny the dog chases the ball, Pip herds it back. A very tidy kickabout."),
            ),
        ),
        Bond(
            "goodboys.pip", "goodboys.blue", Tie.RIVALS,
            "Every night at nine Pip tries to herd Blue home to bed, and every night Blue argues the whole way, then sneaks back out to howl at the moon.",
            listOf(
                Scene(Together.TAG, "Pip the collie herds Blue toward bed. Blue zigzags. Pip zigzags faster."),
                Scene(Together.CHAT, "Blue tells Pip the collie it's barely dark. Pip points at the moon. Blue howls at it."),
                Scene(Together.SCUFFLE, "Pip the collie blocks the gate. Blue tries to get past. Paws everywhere!"),
            ),
        ),

        // Fancy Cats
        Bond(
            "fancycats.pearl", "fancycats.cloud", Tie.FAMILY,
            "Sisters who arrived at the Frost Castle in the same velvet hatbox, Pearl on top and Cloud squashed underneath. Cloud has never complained, and Pearl has never once moved over.",
            listOf(
                Scene(Together.NAP, "Pearl naps on Cloud. Cloud goes floppy. Both are very comfortable."),
                Scene(Together.HUG, "Cloud flops onto Pearl at noon exactly. Pearl allows it."),
                Scene(Together.CHAT, "Pearl complains about the morning. Cloud agrees with every word."),
            ),
        ),
        Bond(
            "fancycats.miso", "fancycats.bao", Tie.FAMILY,
            "Miso is Bao's big brother: the loudest cat in the castle and the quietest. He talks for both of them, and lately he has started leaving gaps in case she wants a turn.",
            listOf(
                Scene(Together.CHAT, "Miso tells Bao the cat all the news. All of it. She nods once."),
                Scene(Together.CHAT, "Miso leaves a gap for Bao the cat to talk. She fills it. He's thrilled."),
                Scene(Together.HUG, "It gets loud. Bao the cat hides behind Miso, who gets louder to cover her."),
            ),
        ),
        Bond(
            "fancycats.pearl", "fancycats.miso", Tie.RIVALS,
            "Pearl does not wake before noon, and Miso has never once waited until noon to say anything. Every morning he has news, and every morning she has a paw over her eyes.",
            listOf(
                Scene(Together.CHAT, "Miso yowls the morning news. Pearl lifts one paw. 'Noon, darling.'"),
                Scene(Together.SCUFFLE, "Miso wakes Pearl at eleven. A very fluffy squabble!"),
                Scene(Together.DANCE, "Miso and Pearl have a dance-off. Pearl wins without getting up."),
            ),
        ),

        // Smol Dogs
        Bond(
            "smoldogs.waffles", "smoldogs.bean", Tie.FAMILY,
            "Cousins with the same squashed nose. Bean bounces on Waffles to wake him up, and he has never once minded, because he's usually asleep again before she lands.",
            listOf(
                Scene(Together.NAP, "Waffles snores. Bean uses him as a pillow. He snores louder."),
                Scene(Together.TAG, "Bean bounces on Waffles. He wakes up, chases her one step, then naps."),
                Scene(Together.HUG, "Bean and Waffles squash noses. That's a hug, for them."),
            ),
        ),
        Bond(
            "smoldogs.pompom", "smoldogs.frank", Tie.BEST_FRIENDS,
            "Frank is long and Pom Pom is loud, so she rides on his back like a captain on a very slow ship, yapping 'left!' and 'right!', and he goes wherever she points.",
            listOf(
                Scene(Together.TAG, "Pom Pom rides Frank across town. 'Left! LEFT!' Frank goes left. Eventually."),
                Scene(Together.CHAT, "Frank asks what's round the corner. Pom Pom yaps at it to find out."),
                Scene(Together.HIGHFIVE, "Pom Pom and Frank reach the end of Cozy Street. Tiny paw five!"),
            ),
        ),
        Bond(
            "smoldogs.waffles", "smoldogs.pompom", Tie.RIVALS,
            "Waffles snores all night and Pom Pom yaps all morning, and they share a basket at the Tiny Garage. Each says the other is the loudest dog in town, and both are right.",
            listOf(
                Scene(Together.CHAT, "Pom Pom yaps at Waffles to stop snoring. He snores at her to stop yapping."),
                Scene(Together.SCUFFLE, "Waffles and Pom Pom fight over the quiet corner. Neither is quiet!"),
                Scene(Together.DANCE, "Pom Pom spins, Waffles snores in time. The garage calls it a draw."),
            ),
        ),

        // Chill Club
        Bond(
            "chillclub.momo", "chillclub.mochijr", Tie.FAMILY,
            "Momo is Mochi Jr's big brother, and Mochi Jr has walked exactly one step behind him since the day he could walk. Momo has never once walked fast enough to lose him.",
            listOf(
                Scene(Together.NAP, "Mochi Jr naps against Momo the capybara's side. Neither moves for hours."),
                Scene(Together.CHAT, "Mochi Jr whispers to the back of Momo's head. Momo the capybara nods. Slowly."),
                Scene(Together.HUG, "Momo the capybara leans on Mochi Jr, very gently. Mochi Jr leans back."),
            ),
        ),
        Bond(
            "chillclub.ember", "chillclub.shelly", Tie.BEST_FRIENDS,
            "Ember climbs to the top of everything and Shelly floats along the bottom, so Ember shouts down what she can see and Shelly holds her paw on the way back.",
            listOf(
                Scene(Together.CHAT, "Ember the red panda shouts down the view. Shelly claps from the pond."),
                Scene(Together.HUG, "Ember the red panda climbs down. Shelly is waiting with a paw. They hold on."),
                Scene(Together.TAG, "Shelly and Ember the red panda play tag round the Lily Pond. Ember cheats. Upward."),
            ),
        ),
        Bond(
            "chillclub.ember", "chillclub.momo", Tie.RIVALS,
            "Every week Ember bets Momo she can make him hurry, and every week Momo wins by not moving. She has tried tickling, racing and shouting 'Cake!', and he has not once sped up.",
            listOf(
                Scene(Together.TAG, "Ember the red panda races round Momo. He stays exactly where he is. He wins."),
                Scene(Together.CHAT, "Ember the red panda shouts 'Cake!' Momo the capybara says 'Lovely. Later.'"),
                Scene(Together.SCUFFLE, "Ember the red panda climbs on Momo the capybara. He doesn't budge. Splash!"),
            ),
        ),

        // Park Pals
        Bond(
            "parkpals.yuzu", "parkpals.daisy", Tie.FAMILY,
            "Sisters from the same basket at the Hoops Court. Daisy is the only dog in town allowed to sit on Yuzu, and Yuzu side-eyes anybody who notices.",
            listOf(
                Scene(Together.NAP, "Daisy curls up on Yuzu. Yuzu sighs and lets her."),
                Scene(Together.HUG, "Daisy hugs Yuzu. Yuzu says 'Hmph.' Her tail says something else."),
                Scene(Together.CHAT, "Yuzu grumbles about the park. Daisy sweetly agrees with all of it."),
            ),
        ),
        Bond(
            "parkpals.toast", "parkpals.scout", Tie.BEST_FRIENDS,
            "Toast chases things he can see and Scout chases things he can smell, so together they find absolutely everything, usually by running into it.",
            listOf(
                Scene(Together.TAG, "Toast and Scout chase a ball and a smell. They find both."),
                Scene(Together.FOOTBALL, "Toast kicks, Scout sniffs out where it went. Goal-ish!"),
                Scene(Together.HIGHFIVE, "Scout cracks a lost-and-found case. Toast bounces in for a high five."),
            ),
        ),
        Bond(
            "parkpals.yuzu", "parkpals.toast", Tie.RIVALS,
            "Toast has asked Yuzu to play fetch every single day for three years. She has said no every single day, and he is still completely sure that tomorrow is the day.",
            listOf(
                Scene(Together.CHAT, "Toast drops a ball at Yuzu's feet. Yuzu looks at the sky."),
                Scene(Together.TAG, "Toast bounces round Yuzu until she chases him. One step. He's thrilled."),
                Scene(Together.SCUFFLE, "Toast tries to make Yuzu play. A small, grumpy squabble!"),
            ),
        ),

        // Big Fluffs
        Bond(
            "bigfluffs.moose", "bigfluffs.noodle", Tie.FAMILY,
            "Moose is Noodle's big brother, and on cold nights he lies on top of her like the fur coat she never had.",
            listOf(
                Scene(Together.NAP, "Moose lies on Noodle like a blanket. She says 'Ahh.'"),
                Scene(Together.HUG, "Noodle asks Moose how he really is. He flops on her. That's an answer."),
                Scene(Together.CHAT, "Moose and Noodle talk about feelings. Moose has a big one about sardines."),
            ),
        ),
        Bond(
            "bigfluffs.moose", "bigfluffs.ziggy", Tie.BEST_FRIENDS,
            "Ziggy zooms all night and sleeps all morning in a spotted heap on top of Moose, who hasn't moved since she first landed on him and doesn't intend to.",
            listOf(
                Scene(Together.NAP, "Ziggy sleeps in a spotted heap on Moose. Moose doesn't dare move."),
                Scene(Together.TAG, "Ziggy zooms round and round Moose. He turns his head. Slowly."),
                Scene(Together.HUG, "Ziggy crashes into Moose at full speed. He calls it a hug."),
            ),
        ),
        Bond(
            "bigfluffs.earlgrey", "bigfluffs.ziggy", Tie.BEEF,
            "Every night at three o'clock Ziggy zooms across the library, over the shelves and straight over Earl Grey, and he has filed a formal complaint with Boss every morning for a year.",
            listOf(
                Scene(Together.SCUFFLE, "Ziggy zooms over Earl Grey at three. Furious grey fluff!"),
                Scene(Together.CHAT, "Earl Grey reads Ziggy his complaint. She's asleep by line two."),
                Scene(Together.CHAT, "Ziggy zooms past. Earl Grey says 'Hmph.' She's already gone."),
            ),
        ),

        // Pocket Pets
        Bond(
            "pocketpets.peanut", "pocketpets.snowball", Tie.FAMILY,
            "Hamster brother and sister from the same cosy nest on Cozy Street. Peanut runs everywhere and Snowball sleeps everywhere, usually in the middle of Peanut's wheel.",
            listOf(
                Scene(Together.NAP, "Snowball naps in Peanut's wheel. He runs round her. Very carefully."),
                Scene(Together.COOK, "Peanut and Snowball cook seed soup. Snowball saves hers for later. In her cheeks."),
                Scene(Together.HUG, "Peanut hugs Snowball goodnight, then runs three more laps."),
            ),
        ),
        Bond(
            "pocketpets.clover", "pocketpets.pudding", Tie.FAMILY,
            "Lop-eared brother and sister. Pudding says hello to everyone, which means Clover never has to, and he's starting to wonder whether he'd like to, just once.",
            listOf(
                Scene(Together.CHAT, "Pudding the lop says hello for Clover. He lifts one ear. Thanks."),
                Scene(Together.HUG, "Pudding the lop hugs Clover. He hides behind her ears."),
                Scene(Together.COOK, "Clover the lop and Pudding bake carrot cake. Pudding shares it with everyone."),
            ),
        ),
        Bond(
            "pocketpets.peanut", "pocketpets.clover", Tie.RIVALS,
            "Clover hides and Peanut finds him, every time, then shouts 'FOUND YOU!' so loudly that the whole street knows, which is the exact opposite of what a hiding spot is for.",
            listOf(
                Scene(Together.TAG, "Peanut finds Clover the lop. 'FOUND YOU!' Clover hops off to hide again."),
                Scene(Together.CHAT, "Clover the lop asks Peanut to be quieter. Peanut says 'OKAY!'"),
                Scene(Together.SCUFFLE, "Peanut dives into Clover the lop's hiding spot. A furry little squabble!"),
            ),
        ),

        // ═════════════ Name twins ═════════════

        Bond(
            "catcafe.biscuit", "heroes.biscuit", Tie.FRIENDS,
            "Two Biscuits, both famous for napping on duty. Half the General's 'asleep on duty' notes go to the ginger cat, who sleeps on them, which Captain Biscuit says is exactly the right response.",
            listOf(
                Scene(Together.NAP, "Captain Biscuit and Biscuit the cat nap on the clock tower. The General writes up both."),
                Scene(Together.CHAT, "Both Biscuits swap the mail that went to the wrong one. Then they yawn."),
                Scene(Together.NAP, "Biscuit the cat curls up on Captain Biscuit's big blanket. A strategic nap."),
            ),
        ),
        Bond(
            "fancycats.bao", "bakery.bao", Tie.FRIENDS,
            "Bao the cat kept getting Bao the bunny's prank mail, rude bun and all, and ate it all politely. Now he folds her a tiny bun with folded-down ears every morning, the gentlest joke he has ever made.",
            listOf(
                Scene(Together.COOK, "Bao the bunny folds Bao the cat a bun with folded ears. She folds hers back."),
                Scene(Together.CHAT, "Both Baos sort their mixed-up mail. He tells a joke. She smiles. Quietly."),
                Scene(Together.HUG, "Bao the cat brings Bao the bunny a fan letter that was really his. He hugs her."),
            ),
        ),
        Bond(
            "pocketpets.clover", "foxden.clover", Tie.FRIENDS,
            "They met hiding behind the same app icon at the Spring Fair. The two Clovers have been quietly delighted with each other ever since, though Liya keeps mixing up their letters.",
            listOf(
                Scene(Together.CHAT, "Both Clovers hide behind the same icon. They say 'hi' at once. Then nothing. Lovely."),
                Scene(Together.COFFEE, "The two Clovers share dandelion tea and swap each other's letters back."),
                Scene(Together.NAP, "Both Clovers nap in a heap at the Fox Den. Even Maple can't tell whose ears are whose."),
            ),
        ),
        Bond(
            "goodboys.sunny", "pond.sunny", Tie.FRIENDS,
            "When anyone shouts 'Sunny!' both of them come, so they decided to come together: Sunny the chick rides on Sunny the dog's head, and Pocketville has never been woken so cheerfully.",
            listOf(
                Scene(Together.TAG, "Sunny the dog gallops round the pond. Sunny the chick rides on top, chirping."),
                Scene(Together.HIGHFIVE, "Both Sunnys answer the same shout. A paw-and-wing high five."),
                Scene(Together.HUG, "Sunny the chick snuggles into Sunny the dog's fur. Both go quiet. Briefly."),
            ),
        ),
        Bond(
            "pocketpets.pudding", "court.pudding", Tie.FRIENDS,
            "People keep thanking Pudding the lop for carrying the first lantern on the night of the Great Blackout, and she sends every single thank-you on to Sir Pudding, who goes pink every time.",
            listOf(
                Scene(Together.CHAT, "Pudding the lop passes on today's thank-yous. Sir Pudding goes pink."),
                Scene(Together.HUG, "Pudding the lop hugs Sir Pudding. He bows. Then hugs back. Briefly."),
                Scene(Together.COFFEE, "Both Puddings share a cup of buna. The lop talks, the knight nods."),
            ),
        ),
        Bond(
            "chillclub.momo", "bakery.momo", Tie.RIVALS,
            "The Nap-Off now has two Momos, and the judges keep writing 'Momo' on the scoreboard without saying which. The bunny is sure she won last year; the capybara is sure it doesn't matter, which annoys her even more.",
            listOf(
                Scene(Together.NAP, "Both Momos nap for the Nap-Off. The scoreboard just says 'Momo'."),
                Scene(Together.CHAT, "Momo the bunny says she won. Momo the capybara says 'Lovely.' She's furious."),
                Scene(Together.NAP, "Momo the capybara and Momo the bunny nap back to back. The judges nap too."),
            ),
        ),
        Bond(
            "chillclub.ember", "foxden.ember", Tie.FRIENDS,
            "From a distance they're both red and bushy-tailed, so people mix them up all day. The fox is first to everything and the red panda is last to everything, and up on the signal tower the fox is learning what it's like to stop.",
            listOf(
                Scene(Together.TAG, "Ember the fox races up the tower. Ember the red panda is already there. Since sunrise."),
                Scene(Together.CHAT, "Both Embers sit on top of the signal tower. The fox fidgets. Then doesn't."),
                Scene(Together.HIGHFIVE, "Someone congratulates the wrong Ember. Both Embers high-five anyway."),
            ),
        ),
        Bond(
            "goodboys.pip", "dino.pip", Tie.FRIENDS,
            "When Astro shouts 'Pip, the compass!' both Pips come running. The dino holds the compass, the collie keeps the expedition in a neat line, and Astro says it's the best-organised science in town.",
            listOf(
                Scene(Together.TAG, "Astro calls 'Pip!' Pip the collie and Pip the dino race up Observatory Hill."),
                Scene(Together.CHAT, "Pip the dino asks why. Pip the collie asks where. Nobody knows. Fascinating."),
                Scene(Together.HIGHFIVE, "Both Pips finish an expedition. A paw-and-claw high five."),
            ),
        ),
        Bond(
            "chillclub.mochijr", "midnight.mochi", Tie.MENTOR,
            "Mochi from the clock tower said Mochi Jr was the roundest mochi she'd ever seen and let him borrow her name, and he thinks she is the bravest cat in Pocketville, even at fifteen percent.",
            listOf(
                Scene(Together.CHAT, "Mochi counts the battery bars to Mochi Jr like a bedtime story."),
                Scene(Together.NAP, "Mochi Jr falls asleep at bar three. Mochi keeps counting, softly."),
                Scene(Together.HUG, "Mochi panics at fifteen percent. Mochi Jr leans on her. She breathes."),
            ),
        ),
        Bond(
            "smoldogs.waffles", "blocks.waffle", Tie.FRIENDS,
            "Every breakfast order for Waffle's pancakes seems to end up delivered to Waffles the pug, so now she just makes two stacks, and he naps under her griddle in case one falls.",
            listOf(
                Scene(Together.COOK, "Waffle flips a pancake. Waffles the pug catches it. Mostly."),
                Scene(Together.NAP, "Waffles the pug snores under Waffle's griddle. She hums along."),
                Scene(Together.CHAT, "Waffle asks Waffles the pug if he took the order. He's asleep on it."),
            ),
        ),

        // ═════════════ Friends round town ═════════════

        Bond(
            "catcafe.patches", "midnight.ginger", Tie.BEST_FRIENDS,
            "Ginger sits on whatever's important and Patches pushes it off the table. They met over one of Boss's memos, and nothing on any table in Clock Square has been safe since.",
            listOf(
                Scene(Together.TAG, "Patches and Ginger race across the rooftops, knocking off a hat each."),
                Scene(Together.CHAT, "Ginger sits on Boss's memo. Patches pushes it off. Teamwork."),
                Scene(Together.HIGHFIVE, "Patches and Ginger clear a whole café table. Paw five!"),
            ),
        ),
        Bond(
            "bigfluffs.earlgrey", "pixeltown.boss", Tie.FRIENDS,
            "Earl Grey is the only one who comes to Boss's meeting every hour, on the hour, and sits at the head of the table looking unimpressed. Boss has finally been taken seriously by a cat.",
            listOf(
                Scene(Together.CHAT, "Boss reads the agenda. Earl Grey listens with one eye. Meeting closed."),
                Scene(Together.COFFEE, "Boss and Earl Grey take tea at the top of the hour. No milk. Very serious."),
                Scene(Together.HIGHFIVE, "Boss offers Earl Grey a handshake. Earl Grey offers one paw. Deal."),
            ),
        ),
        Bond(
            "pocketpets.snowball", "bakery.latte", Tie.FRIENDS,
            "Snowball was the first in town to stuff two of Latte's tiny cinnamon rolls into her cheeks and ask, very muffled, 'Who made these?' Latte wrote it on a card and keeps it in her apron pocket.",
            listOf(
                Scene(Together.COOK, "Latte bakes tiny cinnamon rolls. Snowball tests six. 'Mmf! Who made these?'"),
                Scene(Together.NAP, "Snowball naps by the warm ovens. Latte tucks a napkin over her."),
                Scene(Together.HUG, "Latte hugs Snowball. Snowball's cheeks are too full to hug back. She tries."),
            ),
        ),
        Bond(
            "catcafe.pepper", "heroes.shadow", Tie.MENTOR,
            "The night the lights came back on after the Great Blackout, Pepper sat on her windowsill feeling far too easy to see, and in the morning there was a fish on it. She has been watching Shadow ever since, learning to be that kind of quiet.",
            listOf(
                Scene(Together.CHAT, "Pepper watches Shadow land without a sound. She tries it. Almost."),
                Scene(Together.NAP, "Shadow and Pepper nap on the same dark rooftop. Not a word. Perfect."),
                Scene(Together.HIGHFIVE, "Pepper sneaks up on Shadow. He's impressed. A tiny, silent high five."),
            ),
        ),
        Bond(
            "chillclub.shelly", "arctic.pebble", Tie.FRIENDS,
            "The day they met, Shelly told Pebble he was her second-favourite pebble. He found it confusing and secretly lovely, and now they belly-slide across the ice rink together, paw in flipper.",
            listOf(
                Scene(Together.TAG, "Shelly and Pebble belly-slide across the ice rink, paw in flipper."),
                Scene(Together.CHAT, "Shelly shows Pebble her favourite stone. Pebble says 'It's fine.' He means it."),
                Scene(Together.NAP, "Shelly and Pebble float on the pond, holding on so neither drifts."),
            ),
        ),
        Bond(
            "smoldogs.bean", "habesha.selam", Tie.FRIENDS,
            "On Bean's first day in town she heard Selam say 'beans' and raced over, sure she was being called. She stayed for all three rounds, and Selam has saved her a little bowl of popcorn every afternoon since.",
            listOf(
                Scene(Together.COFFEE, "Selam starts roasting the beans. Bean comes running. Every single time."),
                Scene(Together.COOK, "Selam pops the popcorn. Bean catches every one that jumps out."),
                Scene(Together.HUG, "Selam scratches behind Bean's big ears. Bean melts onto the grass."),
            ),
        ),
        Bond(
            "bigfluffs.noodle", "pixeltown.gran", Tie.FRIENDS,
            "Gran has knitted Noodle seven jumpers, one for every day of the week, and Noodle is the only one in town who asks Gran how she really is. Gran says 'Fine, dear', and Noodle stays for another cup anyway.",
            listOf(
                Scene(Together.HUG, "Gran pulls a new jumper over Noodle's head. Noodle says 'Ahh.'"),
                Scene(Together.CHAT, "Noodle asks Gran how she really is. Gran tells her. For once."),
                Scene(Together.COFFEE, "Gran and Noodle share tea. Noodle holds the warm cup for ages."),
            ),
        ),
        Bond(
            "goodboys.blue", "spooky.boo", Tie.BEST_FRIENDS,
            "The first night Blue howled at the moon, Boo floated out and glowed so brightly she lit half the woods, because at last somebody had looked up with her and said something. They watch it together every night now.",
            listOf(
                Scene(Together.CHAT, "Boo points at the moon. Blue howls 'Aooooh!' Boo says that counts as 'Oh!'"),
                Scene(Together.DANCE, "Blue and Boo dance under the moon. Somewhere, Cocoa shuts his window."),
                Scene(Together.HUG, "Boo glows, Blue wags. They watch the moon until midnight."),
            ),
        ),
        Bond(
            "goodboys.marshmallow", "pixeltown.gran", Tie.FRIENDS,
            "Every Thursday Gran brushes Marshmallow and spins what comes off into yarn, so half the scarves in Pocketville are partly him, and he loves sniffing people to find out which.",
            listOf(
                Scene(Together.HUG, "Gran brushes Marshmallow. Fluff everywhere. Enough for three scarves."),
                Scene(Together.CHAT, "Marshmallow sniffs a brand-new scarf. It's him! Gran winks."),
                Scene(Together.COOK, "Gran bakes, Marshmallow taste-tests. The biscuits come out a bit fluffy."),
            ),
        ),
        Bond(
            "parkpals.toast", "kickabout.rocket", Tie.FRIENDS,
            "Rocket celebrates every goal with a knee slide and Toast belly-slides right beside him, and Streamz says the two of them are the best clip of every week.",
            listOf(
                Scene(Together.HIGHFIVE, "Rocket scores. Toast belly-slides beside him. Paw-and-hand five!"),
                Scene(Together.FOOTBALL, "Rocket shoots from halfway. Toast chases it on both sides of the fence."),
                Scene(Together.DANCE, "Rocket and Toast do a goal dance. Toast's is mostly bouncing."),
            ),
        ),
        Bond(
            "pocketpets.peanut", "midnight.mochi", Tie.FRIENDS,
            "Peanut runs laps on the Big Battery to charge it, and Mochi counts every percent out loud and cheers. She has finally found something in town that doesn't run out, at least until he needs a nap.",
            listOf(
                Scene(Together.CHAT, "Mochi counts the percent. Peanut runs faster. 'SIXTEEN!'"),
                Scene(Together.HIGHFIVE, "The Big Battery hits fifty. Mochi and Peanut high-five from the top."),
                Scene(Together.NAP, "Peanut naps mid-lap. Mochi panics. Then naps beside him."),
            ),
        ),
        Bond(
            "smoldogs.frank", "blocks.brick", Tie.FRIENDS,
            "Brick discovered that Frank is exactly a brick and a half long, and now the whole Build Yard measures in Franks. Brick grumbles about it, but he answers every single one of Frank's questions.",
            listOf(
                Scene(Together.CHAT, "Frank asks Brick why it's square. Brick explains. For an hour."),
                Scene(Together.HIGHFIVE, "Brick measures a new wall: exactly nine Franks. A small, proud high five."),
                Scene(Together.HUG, "Frank gets stuck in a pipe. Brick eases him out, grumbling, very gently."),
            ),
        ),
        Bond(
            "dino.sol", "bigfluffs.moose", Tie.MENTOR,
            "Sol worries he's too big and clumsy for anything, so he follows Moose around to learn how to be enormous and gentle at the same time. Moose teaches him by moving very, very slowly.",
            listOf(
                Scene(Together.TAG, "Sol and Moose play the slowest tag in Pocketville. Nothing gets knocked over."),
                Scene(Together.HUG, "Sol hugs Moose. Gently. Nothing breaks. Sol is amazed."),
                Scene(Together.NAP, "Moose naps across the daycare door. Sol naps beside him. Careful snores."),
            ),
        ),
        Bond(
            "fancycats.cloud", "bears.snow", Tie.FRIENDS,
            "Snow had been cold his whole life, until Cloud draped herself across his shoulders one morning and went floppy. Now she walks to the Bear Cabin every day to be his scarf.",
            listOf(
                Scene(Together.HUG, "Cloud flops over Snow's shoulders. He stops shivering."),
                Scene(Together.NAP, "Snow naps by the stove with Cloud on top. Ginger can't steal this spot."),
                Scene(Together.CHAT, "Snow says 'b-b-b-thank you'. Cloud purrs 'any time'."),
            ),
        ),
        Bond(
            "parkpals.scout", "pond.moss", Tie.FRIENDS,
            "Moss has a little brass key that fits no lock in town, and Scout has taken the case. He has sniffed four hundred and twelve keyholes so far, and Moss carries the jar.",
            listOf(
                Scene(Together.CHAT, "Moss holds up the key. Scout sniffs it. 'Keyhole four-one-three!'"),
                Scene(Together.TAG, "Scout follows a smell, Moss follows Scout. Both end up in the pond."),
                Scene(Together.HIGHFIVE, "Scout and Moss rule out another keyhole. A hopeful high five."),
            ),
        ),

        // ═════════════ Rivals and petty beef ═════════════

        Bond(
            "fancycats.pearl", "midnight.sesame", Tie.RIVALS,
            "Sesame has slept on the clock tower's minute hand all her life. Pearl took the hour hand, called the minute hand 'for cats in a hurry', and they have been politely furious with each other ever since.",
            listOf(
                Scene(Together.NAP, "Pearl and Sesame nap on the clock hands, each facing the other way."),
                Scene(Together.CHAT, "Sesame wakes on the hour. Pearl calls it showing off. Sesame says it's three o'clock."),
                Scene(Together.SCUFFLE, "The hands meet at noon. So do Pearl and Sesame. A fluffy squabble!"),
            ),
        ),
        Bond(
            "parkpals.yuzu", "pixelstars.streamz", Tie.BEEF,
            "Streamz's chat begs every day to see Yuzu's famous side-eye, and Yuzu has never once let a camera see her face. Streamz's channel is now mostly the back of an orange head.",
            listOf(
                Scene(Together.CHAT, "Streamz points the camera at Yuzu. Yuzu turns round. The chat groans."),
                Scene(Together.SCUFFLE, "Streamz sneaks up for a close-up. Yuzu squares up. The camera goes flying!"),
                Scene(Together.CHAT, "Yuzu side-eyes Streamz with the camera off. Streamz wishes it were on."),
            ),
        ),
        Bond(
            "pocketpets.peanut", "bits.byte", Tie.RIVALS,
            "Every percent Peanut runs into the Big Battery, Byte nibbles straight back out. She says it's a snack; he says it was a whole lap.",
            listOf(
                Scene(Together.TAG, "Peanut runs a lap. Byte nibbles a percent. Peanut runs faster."),
                Scene(Together.CHAT, "Peanut asks Byte to stop eating his laps. Byte says 'Nom.'"),
                Scene(Together.SCUFFLE, "Peanut catches Byte mid-nibble. Pixels and fur everywhere!"),
            ),
        ),
        Bond(
            "parkpals.daisy", "bigfluffs.earlgrey", Tie.RIVALS,
            "Daisy says Gran's lap is saved for her; Earl Grey says he was there first. They sit on it in strict shifts, and both of them cheat.",
            listOf(
                Scene(Together.CHAT, "Daisy says it's her turn on Gran's lap. Earl Grey says 'Hmph.'"),
                Scene(Together.SCUFFLE, "Daisy and Earl Grey jump on Gran's lap at once. Gran laughs."),
                Scene(Together.NAP, "Daisy and Earl Grey fall asleep on Gran's lap together. Nobody mention it."),
            ),
        ),
        Bond(
            "bigfluffs.ziggy", "heroes.nova", Tie.RIVALS,
            "Nova is the fastest thing in town by day and Ziggy says she's the fastest by night. Once a week at five in the morning they race round Clock Square, then argue about the result until lunch.",
            listOf(
                Scene(Together.TAG, "Nova and Ziggy race round Clock Square at dawn. Photo finish!"),
                Scene(Together.CHAT, "Ziggy says she won. Nova says she lapped her. They argue till noon."),
                Scene(Together.SCUFFLE, "Nova and Ziggy both claim the finish line. Spots and sparks!"),
            ),
        ),
    )
}
