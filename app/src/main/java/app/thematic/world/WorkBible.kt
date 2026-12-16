package app.thematic.world

import app.thematic.engine.Together

/**
 * The people at their desks and at work: the Night Coders, Pixel Studio, the Job Squad and the Green Thumbs, and
 * who they are in Pocketville.
 *
 * Where they live: the Night Coders keep the Pixel Arcade's back room lit all night, Pixel Studio paints and records
 * around Clock Square, the Job Squad keeps the town fed, built, safe and pointed at the stars, and the Green Thumbs
 * grow everything on Cozy Street.
 *
 * Name twins (the town news always says which one): two Lattes (the coder cat and the baker bunny), two Sprouts (the
 * gardener frog and the bubble dragon) and two Honeys (the beekeeper chick and the honey bear). Patch the bunny is
 * not Patches the cat, and both of them would like that noted.
 */
object WorkBible {

    val bios: List<Bio> = listOf(

        // ── Night Coders ─────────────────────────────────────────────────

        Bio(
            id = "nightcoders.ducky",
            role = "The town's best listener, a chick in very round glasses",
            story = "Ducky sits on the corner of the Pixel Arcade's back desk and says almost nothing, and that is exactly why everyone comes to her. You explain your problem to her out loud, slowly, from the start, and somewhere around the middle you hear yourself say the answer, and Ducky nods as if she knew all along. Half of Pocketville's broken things have been fixed this way, including Beep's horn, Gran's knitting pattern and once, memorably, the clock tower. She wears her glasses because they make her look like she's thinking, and she is, mostly about the pond.",
            wants = "To hear somebody explain something all the way to the end without fixing it halfway.",
            fear = "That one day someone will ask her a question and actually wait for an answer.",
            quirk = "She tilts her head a little further for every sentence, until she's nearly upside down.",
            home = Place.ARCADE, work = Place.ARCADE, hangout = Place.POND,
            wake = 9, sleep = 1,
            lines = listOf("Mm-hm. Go on.", "From the start, then.", "...", "Oh! You fixed it!", "Peep. That means yes."),
        ),
        Bio(
            id = "nightcoders.latte",
            role = "Coder cat who types to slow beats all night",
            story = "Latte the coder is a tabby in a hoodie and pink headphones who works best after everyone else has gone to bed, typing to slow music in the Pixel Arcade's back room while the screens glow. When something she's made works the very first time, she purrs so loudly that Nocturne makes her take the headphones off and do it again, to be sure. She shares her name with Latte the baker bunny, which means the arcade gets cinnamon-roll deliveries meant for the bakery and the bakery gets bug reports, and both Lattes have decided this is the best mix-up in town. She drinks her namesake cold, by accident, every single night.",
            wants = "To make something that works the first time, while somebody is watching.",
            fear = "That the thing that worked last night won't work in the morning.",
            quirk = "Her tail keeps time with whatever's in her headphones, even when she's asleep.",
            home = Place.ARCADE, work = Place.ARCADE, hangout = Place.BAKERY,
            wake = 13, sleep = 4,
            lines = listOf("One more try. One more.", "It works! Wait. It works?", "Shh, this part's tricky.", "Which Latte? The cat one.", "Purr. First try. Purrrr."),
        ),
        Bio(
            id = "nightcoders.patch",
            role = "Bunny who fixes little things nobody asked about",
            story = "Patch notices the wobbly table leg, the gate that squeaks and the noticeboard pin that's about to fall, and by the time anyone else notices, there's a sticky note on it saying 'fixed, love Patch'. She carries a roll of notes in every colour behind one ear and leaves them all over Pocketville, so you can follow her morning by the trail. Patches the cat knocks things off tables and Patch the bunny puts them back, and they have been doing this to the same teacup for a year now, which both of them refuse to call a game. Nocturne calls half of what she fixes 'features', and she fixes those too.",
            wants = "To walk through Pocketville once and find nothing left to fix.",
            fear = "That she'll fix something somebody loved just the way it was.",
            quirk = "She can't pass a crooked picture without straightening it, even in other people's houses.",
            home = Place.COZY_STREET, work = Place.GARAGE, hangout = Place.ARCADE,
            wake = 7, sleep = 22,
            lines = listOf("Hold still. There. Fixed.", "I left you a note!", "That squeak? Gone.", "Patches! Not again!", "It's not a feature, Nocturne."),
        ),
        Bio(
            id = "nightcoders.nocturne",
            role = "Night-owl penguin who calls every surprise a feature",
            story = "Nocturne is wide awake at three in the morning and not one minute before noon, and he keeps the Hill Observatory's night shift in sunglasses, because the screens are bright and his reputation is cool. Whenever something does what nobody expected, he folds his flippers and says 'that's a feature', and he is right more often than Patch would like. He and Blue the husky are the only two in town who think nine o'clock is the start of the evening, and they meet on the observatory steps around midnight to complain about everyone else's bedtime. He says he doesn't like company. He has never once left before Blue does.",
            wants = "A town that stays up late, just once, and admits it was fun.",
            fear = "Mornings. All of them. Especially the early ones.",
            quirk = "He keeps his sunglasses on indoors, at night, in the dark.",
            home = Place.ARCADE, work = Place.OBSERVATORY, hangout = Place.ICE_RINK,
            wake = 13, sleep = 5,
            lines = listOf("That's a feature.", "It's only three. Early.", "Mornings are a bug.", "Blue. Steps. Midnight.", "Leave it. It's fine."),
        ),

        // ── Pixel Studio ─────────────────────────────────────────────────

        Bio(
            id = "pixelstudio.picasso",
            role = "Painter cat who paints with her tail",
            story = "Picasso arrived in Pocketville with a beret, a bandana and a tail that was already three colours, and she has been painting the town with it ever since. Every wall on Clock Square has a Picasso on it somewhere, usually low down and usually still a little wet, and the clock tower cats have learned to check before they sit. She paints whatever Snap photographs, so the two of them spend their mornings chasing the same sunrise, one with a camera and one with a dripping tail. Princess Lumi once asked for a portrait and got a lovely blue swirl, which now hangs in the Frost Castle's great hall.",
            wants = "To paint one picture everyone in town agrees is finished.",
            fear = "That somebody will wash her tail before the paint is dry.",
            quirk = "She leaves a little tail-print signature on everything, including other people.",
            home = Place.COZY_STREET, work = Place.SQUARE, hangout = Place.CASTLE,
            wake = 8, sleep = 22,
            lines = listOf("Hold still. Art takes time.", "It's a bit wet. That's the art.", "Snap! Did you get the light?", "Blue? Today I feel blue.", "Signed. With my tail."),
        ),
        Bio(
            id = "pixelstudio.riff",
            role = "Frog in headphones who makes beats out of any little noise",
            story = "Riff hears music in everything: the drip of the Lily Pond, the creak of the Bear Cabin's door, Gran's knitting needles and the slap of Kickabout FC's boots on the ball. He records it all, chops it up at the Star Studio and plays it back to whoever made it, who usually says they've never sounded so good. Beats from the Build Yard says Riff only samples and doesn't really make anything, and Riff says Beats only makes the same three beats, and the two of them have been battling every Friday on Clock Square for months. Quill's typing is his favourite sound in town, which is a pity, because Quill hardly ever types.",
            wants = "To make a beat out of every single sound in Pocketville.",
            fear = "That one day it'll go quiet and he won't know what to do with his feet.",
            quirk = "He hums along to things nobody else can hear yet.",
            home = Place.POND, work = Place.STUDIO, hangout = Place.ARCADE,
            wake = 9, sleep = 0,
            lines = listOf("Do that again. That sound!", "Boots and cats. Ba-dum!", "Quill, type something. Anything.", "Beats, Friday. Square. You and me.", "Hmm-hmm, ba-dap."),
        ),
        Bio(
            id = "pixelstudio.quill",
            role = "Bear writing a very long story, still on chapter one",
            story = "Quill has been writing the great Pocketville novel for a whole year, and he is very nearly at the end of chapter one, which he keeps starting again because the first sentence isn't quite right yet. He writes at the Little Library's window table every morning, in his round glasses and the green sweater his mother knitted, and every afternoon he naps on his notebook to let the words settle. Yonas the storyteller is his hero, because Yonas never writes anything down and still has a story for every child in town. Riff keeps asking him to type more, for the sound, and Quill keeps saying a sentence can't be rushed.",
            wants = "To write one first sentence so good that he can finally move on to the second.",
            fear = "That when the book is finished, nobody will read past chapter one either.",
            quirk = "He reads every sentence out loud three times, in three different voices.",
            home = Place.CABIN, work = Place.LIBRARY, hangout = Place.CAFE,
            wake = 9, sleep = 21,
            lines = listOf("It was a dark... no.", "Chapter one. Again.", "Yonas, how do you do it?", "Shh, the words are settling.", "Nearly. Very nearly."),
        ),
        Bio(
            id = "pixelstudio.snap",
            role = "Fox photographer who mostly photographs her own tail",
            story = "Snap has taken more photographs than anyone in Pocketville, and the town has counted: about half of them are of the sunrise, the clock tower and her friends, and the other half are of her own fluffy tail, which keeps getting in the way, and which she has decided is simply very photogenic. She takes Picasso to every view in town so Picasso can paint it, and she is the only one who has ever got a proper picture of Pepper, who stared into the lens for an hour and then blinked at exactly the right moment. Her lilac bucket hat is in every group photo, because she always runs into the shot at the last second.",
            wants = "One photo of the whole town together, smiling, with no tail in it.",
            fear = "That the best moment will happen while she's changing the film.",
            quirk = "She frames everything with her paws before she looks at it properly.",
            home = Place.WOODS, work = Place.SQUARE, hangout = Place.HOLLOW,
            wake = 5, sleep = 21,
            lines = listOf("Everybody squish in!", "Hold that face!", "Oh. My tail again.", "Pepper! Perfect!", "One more. Just one."),
        ),

        // ── Job Squad ────────────────────────────────────────────────────

        Bio(
            id = "jobsquad.coco",
            role = "Head chef who tastes everything twice, just to be sure",
            story = "Coco came to Pocketville to open the diner Sizzle has been promising the town for years, and she has been tasting her way through Clock Square ever since, twice, just to be sure. Her kitchen runs on three rules: taste it, taste it again, and never let Sizzle near the salt. Socks the tuxedo cat has eaten at every table in town, and Coco is the first chef who ever asked him what he thought, which is why the diner's corner table already has his name on a card, waiting. She hums while she stirs, and the whole square can tell from the tune whether it's soup or stew.",
            wants = "To open the diner's doors and see every seat in Pocketville full.",
            fear = "That something will leave her kitchen tasted only once.",
            quirk = "She tastes everything twice, even water, even toast.",
            home = Place.COZY_STREET, work = Place.SQUARE, hangout = Place.CAFE,
            wake = 5, sleep = 21,
            lines = listOf("Taste. Taste again. Good.", "Sizzle! The salt! Put it down!", "Socks, your table's ready.", "Soup's on. Come, come!", "Just one more spoon."),
        ),
        Bio(
            id = "jobsquad.max",
            role = "Builder who makes tiny things all day, hard hat on",
            story = "Max can build anything as long as it's small: a bridge for the ants on Cozy Street, a ladder for Mochi Jr to keep up with Momo, a bench outside the Bear Cabin just wide enough for Cocoa's nap. He wears his yellow hard hat everywhere, including to bed, because you never know. He followed Brick around the Build Yard for a month before Brick admitted he was any good, and now Brick grumbles at him exactly as much as at everyone else, which at the Build Yard means respect. The battery bar on the clock tower is his next project, and he has drawn eleven plans for it so far.",
            wants = "To build one thing in Pocketville that everyone uses every single day.",
            fear = "That something he built will wobble when somebody needs it most.",
            quirk = "He measures everything with his thumb, including people's smiles.",
            home = Place.BUILD_YARD, work = Place.BUILD_YARD, hangout = Place.GARAGE,
            wake = 6, sleep = 21,
            lines = listOf("I can build that!", "Hard hat. Safety first.", "Brick, look! It holds!", "Plan number twelve...", "A bit wobbly. Hang on."),
        ),
        Bio(
            id = "jobsquad.nia",
            role = "Astronaut who says the town looks lovely from up there",
            story = "Nia has been higher than anyone in Pocketville, so high that the whole town fitted under her thumb, and she came back down because, she says, the clock tower looked so lovely from up there that she wanted to see it close up again. She lives at the Hill Observatory with Astro, who has a hundred questions about the stars and finally somebody to ask, and the two of them stay up charting the sky with Nocturne grumbling at the next telescope. Boo the ghost asked her whether the round dark shape in the sky really is the moon, and Nia said she'd go and check, which Boo now asks about every single night.",
            wants = "To take everyone in Pocketville up, just once, to see their town from above.",
            fear = "That she'll love the view so much she forgets to come home for dinner.",
            quirk = "She points out where everyone's house is from any hill, even small ones.",
            home = Place.OBSERVATORY, work = Place.OBSERVATORY, hangout = Place.SQUARE,
            wake = 7, sleep = 23,
            lines = listOf("It's lovely from up there.", "Astro, look at that one!", "I'll check the moon, Boo.", "Three, two, one... lunch!", "Your house is right there!"),
        ),
        Bio(
            id = "jobsquad.ray",
            role = "Firefighter, first to every notification, ladder and all",
            story = "Ray is the first to arrive wherever anything happens in Pocketville, ladder over one shoulder, red raincoat flapping, boots on the wrong feet because there wasn't time. In all her years in town there has never been a real fire, because the only dragon is Sprout and he breathes bubbles, so Ray rescues everything else instead: cats from the clock tower, Snowball from her own wheel, a balloon from the top of the Wi-Fi mast. She and Max share a lunch bench at the Tiny Garage, where she tells him what needs building and he tells her what needs rescuing. Beep honks hello every time she passes, and she honks back with her mouth.",
            wants = "To be there in time for every single thing in Pocketville that needs a hand.",
            fear = "That one day somebody will need her and she'll be on the wrong side of town.",
            quirk = "She slides down anything with a pole in it, including the lamp post outside the café.",
            home = Place.GARAGE, work = Place.SQUARE, hangout = Place.PITCH,
            wake = 6, sleep = 22,
            lines = listOf("I'm here! What's up?", "Ladder! Coming through!", "Sprout, that's just bubbles.", "Honk honk, Beep!", "All saved. Who's next?"),
        ),

        // ── Green Thumbs ─────────────────────────────────────────────────

        Bio(
            id = "greenthumbs.barley",
            role = "Farmer bear, up with the sun and asleep by noon",
            story = "Barley gets up before the sun to wake the vegetable patches behind Cozy Street, and by noon he's done so much that he falls asleep wherever he stops, usually on the clock tower in the warm, with his straw hat over his eyes. Mossy the garden cottage lets him grow beans up her walls, and in return he keeps her window boxes the greenest on the street. Everything the town eats that isn't baked or brewed probably came out of his patch, and he can tell you which row it grew in. Cocoa calls him the only bear who naps more than he does, and Barley would argue, but he's asleep.",
            wants = "To grow the biggest pumpkin Pocketville has ever seen, and then share it.",
            fear = "That one year the rain won't come, and his patch will go quiet.",
            quirk = "He talks to his vegetables every morning, and he swears the carrots answer.",
            home = Place.CABIN, work = Place.COZY_STREET, hangout = Place.SQUARE,
            wake = 4, sleep = 19,
            lines = listOf("Morning, beans. Grow!", "Up with the sun. Nap at noon.", "Mossy, your boxes look grand.", "That carrot said thank you.", "Zzz... pumpkin... zzz."),
        ),
        Bio(
            id = "greenthumbs.petal",
            role = "Florist bunny who leaves a flower everywhere she visits",
            story = "Petal runs a little flower stall on the corner of Clock Square, and wherever she goes in Pocketville she leaves a flower behind: on doorsteps, on windowsills, tucked into Gran's knitting basket and once, carefully, behind Coach's whistle. Princess Rosa of the rose garden taught her everything she knows about flowers, and Petal still brings her the first bloom of every season. She knows what every flower means and picks them on purpose, so if Petal gives you a daisy, you've done something kind, and if she gives you a sunflower, you've done something brave. Liya the messenger delivers her bouquets, and they're always on time.",
            wants = "To find the right flower for every single person in town.",
            fear = "Picking the wrong flower for somebody who needed the right one.",
            quirk = "She tucks a flower behind the ear of anyone who stands still long enough.",
            home = Place.COZY_STREET, work = Place.SQUARE, hangout = Place.CASTLE,
            wake = 6, sleep = 21,
            lines = listOf("This one's for you.", "Daisy. You were kind today.", "Rosa! First bloom!", "Hold still. There.", "Every flower means something."),
        ),
        Bio(
            id = "greenthumbs.sprout",
            role = "Gardener frog who waters everything, whether it needs it or not",
            story = "Sprout the gardener waters everything he passes, plants, paths, benches and, when it's running low, the battery on the clock tower, which doesn't help, but he's trying. He looks after the castle gardens with Sprout the baby dragon, the only other Sprout in town, who breathes warm bubbles over the seedlings while Sprout the frog follows with his watering can, and the castle roses have never been so happy. People shout 'Sprout!' across the square and both of them come running, one hopping and one flapping. His yellow boots squeak, and Riff has made three songs out of the squeak.",
            wants = "To make one thing in Pocketville grow that everyone said never would.",
            fear = "That he's given something too much water. Again.",
            quirk = "He waters plastic flowers too, just in case.",
            home = Place.POND, work = Place.COZY_STREET, hangout = Place.CASTLE,
            wake = 6, sleep = 21,
            lines = listOf("Bit dry? Have a drink!", "Which Sprout? The froggy one.", "Grow, little one. Grow!", "Sprout! Bubbles, please!", "Squeak, squeak. That's my boots."),
        ),
        Bio(
            id = "greenthumbs.honey",
            role = "Beekeeper chick who counts every bee in town",
            story = "Honey the beekeeper keeps the hives at the edge of Fox Woods, and she knows every bee in them by name, which is a lot of names, so she counts them on the signal bars every morning, buzzing as she goes. Her bees make the honey that Honey the bear keeps in jars at the Bear Cabin, and the two Honeys meet every Saturday to taste the week's batch, which takes most of the morning and leaves both of them sticky. Her straw hat has a veil she never pulls down, because the bees like her, and she likes them back, loudly. If you hear buzzing in Pocketville and can't see a bee, it's probably her.",
            wants = "To meet every bee in Pocketville and give each one a name.",
            fear = "That she'll lose count and one bee will think she forgot it.",
            quirk = "She buzzes when she's happy, which is almost always.",
            home = Place.COZY_STREET, work = Place.WOODS, hangout = Place.CABIN,
            wake = 5, sleep = 20,
            lines = listOf("Bzz! Four hundred and one!", "Which Honey? The bee one.", "Honey! Saturday! Jars!", "They like me. Bzz.", "Hold still. That's Doris."),
        ),
    )

    val bonds: List<Bond> = listOf(

        // ═════════════ Night Coders ═════════════
        Bond(
            "nightcoders.ducky", "nightcoders.latte", Tie.BEST_FRIENDS,
            "Every night Latte the coder explains her problem to Ducky from the very start, and every night she fixes it halfway through. Ducky has never said a word about it, which is exactly why it works.",
            listOf(
                Scene(Together.CHAT, "Latte the coder explains it to Ducky. Halfway through: 'Oh! I see it!'"),
                Scene(Together.COFFEE, "Ducky and Latte the coder share a very cold latte at 2 a.m."),
                Scene(Together.HIGHFIVE, "It works the first time! Latte the coder and Ducky high-five."),
            ),
        ),
        Bond(
            "nightcoders.patch", "nightcoders.nocturne", Tie.RIVALS,
            "Nocturne calls every surprise a feature, and Patch fixes every feature. They have been undoing each other's work for a year, and neither will admit the other is sometimes right.",
            listOf(
                Scene(Together.SCUFFLE, "'It's a feature!' 'It's a squeak!' Patch and Nocturne go at it."),
                Scene(Together.CHAT, "Patch sticks a note on Nocturne: 'fixed'. He peels it off. She sticks it back."),
            ),
        ),
        Bond(
            "nightcoders.nocturne", "goodboys.blue", Tie.FRIENDS,
            "The only two in town who think nine o'clock is the start of the evening. They meet on the observatory steps at midnight to complain about everyone else's bedtime.",
            listOf(
                Scene(Together.CHAT, "Nocturne and Blue agree: bedtime is a bug. Then Blue yawns."),
                Scene(Together.TAG, "Midnight race up the observatory steps. Nocturne says he let Blue win."),
            ),
        ),
        Bond(
            "nightcoders.patch", "catcafe.patches", Tie.FRIENDS,
            "Patches knocks the café's teacup off the counter and Patch puts it back, every day, the same teacup, for a year. Both of them say it isn't a game.",
            listOf(
                Scene(Together.TAG, "Patches pushes the teacup. Patch catches it. Patches pushes it again."),
                Scene(Together.HIGHFIVE, "The teacup survives a whole week. Patch and Patches high-five."),
            ),
        ),
        Bond(
            "nightcoders.latte", "bakery.latte", Tie.FRIENDS,
            "The two Lattes: the arcade gets the bakery's cinnamon rolls and the bakery gets the arcade's bug reports, and both of them decided this was the best mix-up in town.",
            listOf(
                Scene(Together.COFFEE, "The two Lattes swap deliveries over two lattes. Nobody knows whose is whose."),
                Scene(Together.COOK, "Latte the baker shows Latte the coder how to knead. It works the first time."),
            ),
        ),

        // ═════════════ Pixel Studio ═════════════
        Bond(
            "pixelstudio.picasso", "pixelstudio.snap", Tie.BEST_FRIENDS,
            "Snap photographs every view in Pocketville so Picasso can paint it. They chase the same sunrise every morning, one with a camera and one with a dripping tail.",
            listOf(
                Scene(Together.CHAT, "Snap shows Picasso this morning's sunrise. Picasso paints it orange. Very orange."),
                Scene(Together.HUG, "Picasso hugs Snap. Now Snap has a blue tail too."),
                Scene(Together.DANCE, "Picasso and Snap dance in the paint puddle on Clock Square."),
            ),
        ),
        Bond(
            "pixelstudio.riff", "blocks.beats", Tie.RIVALS,
            "Beats says Riff only samples, and Riff says Beats only makes the same three beats. They battle on Clock Square every Friday, and the crowd gets bigger every week.",
            listOf(
                Scene(Together.DANCE, "Beat battle! Riff drops a pond drip. Beats drops a brick. The square goes wild."),
                Scene(Together.SCUFFLE, "Riff and Beats argue about who had the beat first."),
            ),
        ),
        Bond(
            "pixelstudio.riff", "pixelstudio.quill", Tie.FRIENDS,
            "Quill's typing is Riff's favourite sound in Pocketville, so he keeps begging Quill to write faster, and Quill keeps telling him a sentence can't be rushed.",
            listOf(
                Scene(Together.CHAT, "'Type something, Quill!' 'It was a dark...' 'More!'"),
                Scene(Together.NAP, "Quill naps on his notebook. Riff records the snore."),
            ),
        ),
        Bond(
            "pixelstudio.quill", "habesha.yonas", Tie.MENTOR,
            "Yonas never writes a word down and has a story for every child in town, and Quill, still on chapter one, would give anything to know how.",
            listOf(
                Scene(Together.CHAT, "Quill asks Yonas how a story starts. Yonas starts one. Quill forgets to write it down."),
                Scene(Together.COFFEE, "Yonas and Quill share buna at the library window. Chapter one, again."),
            ),
        ),
        Bond(
            "pixelstudio.snap", "catcafe.pepper", Tie.FRIENDS,
            "Snap is the only one who ever got a proper photo of Pepper, who stared into the lens for an hour and blinked at exactly the right moment.",
            listOf(
                Scene(Together.CHAT, "Pepper stares into Snap's camera. Snap waits. Snap waits some more."),
                Scene(Together.HIGHFIVE, "Snap gets the shot! Pepper does a tiny, proud blink."),
            ),
        ),

        // ═════════════ Job Squad ═════════════
        Bond(
            "jobsquad.coco", "pixeltown.sizzle", Tie.FRIENDS,
            "Coco came to town to open the diner Sizzle has been promising for years. They cook side by side, and Coco keeps the salt where Sizzle can't reach it.",
            listOf(
                Scene(Together.COOK, "Coco and Sizzle cook for the whole square. Coco tastes it twice."),
                Scene(Together.SCUFFLE, "Sizzle reaches for the salt. Coco gets there first."),
                Scene(Together.HIGHFIVE, "Another full lunch rush! Coco and Sizzle high-five with their spatulas."),
            ),
        ),
        Bond(
            "jobsquad.max", "blocks.brick", Tie.MENTOR,
            "Max followed Brick around the Build Yard for a month until Brick admitted he was good. Now Brick grumbles at him like everyone else, which at the Build Yard means respect.",
            listOf(
                Scene(Together.CHAT, "Max shows Brick plan number twelve. Brick grumbles. Max beams."),
                Scene(Together.HIGHFIVE, "Max's little bridge holds! Brick nods. That's a high-five, from Brick."),
            ),
        ),
        Bond(
            "jobsquad.nia", "pixeltown.astro", Tie.BEST_FRIENDS,
            "Astro has a hundred questions about the stars and finally somebody who has been up there. They chart the sky together every clear night at the Hill Observatory.",
            listOf(
                Scene(Together.CHAT, "Astro asks Nia about the stars. Nia answers. Astro asks ninety-nine more."),
                Scene(Together.HUG, "Nia hugs Astro at the top of the hill. 'Your house is right there!'"),
            ),
        ),
        Bond(
            "jobsquad.ray", "court.sprout", Tie.FRIENDS,
            "Pocketville's only dragon breathes bubbles, so Pocketville's firefighter has never had a fire. Ray says Sprout the dragon is the best thing that ever happened to her job.",
            listOf(
                Scene(Together.TAG, "Sprout the dragon blows bubbles. Ray rescues every one of them."),
                Scene(Together.HIGHFIVE, "No fires again this year! Ray and Sprout the dragon high-five."),
            ),
        ),
        Bond(
            "jobsquad.max", "jobsquad.ray", Tie.FRIENDS,
            "They share a lunch bench at the Tiny Garage: Ray tells Max what needs building, and Max tells Ray what needs rescuing.",
            listOf(
                Scene(Together.CHAT, "Ray: 'The mast needs a ladder.' Max: 'On it.'"),
                Scene(Together.COFFEE, "Max and Ray share lunch on the garage bench. Hard hats on."),
            ),
        ),

        // ═════════════ Green Thumbs ═════════════
        Bond(
            "greenthumbs.honey", "bears.honey", Tie.BEST_FRIENDS,
            "The two Honeys: the beekeeper's bees make the honey the bear keeps in jars, and every Saturday they taste the week's batch together, which takes all morning.",
            listOf(
                Scene(Together.COOK, "The two Honeys taste the week's batch. Then taste it again. Sticky!"),
                Scene(Together.HUG, "Honey the bear hugs Honey the beekeeper. Now they're both sticky."),
                Scene(Together.CHAT, "Honey the beekeeper names every bee. Honey the bear tries to keep up."),
            ),
        ),
        Bond(
            "greenthumbs.sprout", "court.sprout", Tie.FRIENDS,
            "The two Sprouts look after the castle gardens: the dragon breathes warm bubbles over the seedlings and the frog follows with his watering can.",
            listOf(
                Scene(Together.CHAT, "Someone shouts 'Sprout!' Both Sprouts come running."),
                Scene(Together.DANCE, "Bubbles and water everywhere: the two Sprouts dance in the garden."),
            ),
        ),
        Bond(
            "greenthumbs.petal", "court.rosa", Tie.MENTOR,
            "Princess Rosa taught Petal everything about flowers, and Petal still brings her the first bloom of every season.",
            listOf(
                Scene(Together.CHAT, "Petal brings Rosa the first bloom of the season. Rosa knows its name."),
                Scene(Together.HUG, "Rosa tucks a rose behind Petal's ear. Petal tucks a daisy behind Rosa's."),
            ),
        ),
        Bond(
            "greenthumbs.barley", "street.mossy", Tie.FRIENDS,
            "Mossy lets Barley grow beans up her walls, and in return he keeps her window boxes the greenest on Cozy Street.",
            listOf(
                Scene(Together.CHAT, "Barley says good morning to Mossy's beans. Mossy says it back."),
                Scene(Together.NAP, "Barley naps against Mossy's wall by noon. The beans keep growing."),
            ),
        ),
    )
}
