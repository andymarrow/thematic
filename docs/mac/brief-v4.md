# Floofs for Mac: living with you (design brief v4)

The owner: "go crazy just for the Mac": things the characters can do on a Mac that they couldn't on a phone, more
intuitive, more interactive, so engaging people watch them for hours, using all the space a Mac has.

## Research (December 2026)

- Pinterest "cat sitting on top of computer monitor", "cat lying on laptop keyboard" (sheets from the first Mac
  research, looked at again), "shimeji desktop pet", "desktop cat pet app mac"; Dribbble "desktop pet", "cursor
  interaction animation character", "tamagotchi interaction" (mostly pet-shop websites: not useful).
- Web: what people love about desktop pets (itch.io desktop pet collections, Shimeji ports, ANeko in the oneko
  line) and Rusty's Retirement (an idle farm in a strip at the bottom of the screen that sold 300k+ copies).

| Reference | What it does | Principle taken | Where it is used |
|---|---|---|---|
| Real cats at computers (Pinterest) | They watch the pointer, bat at it, sit right where you're working, sleep by the keyboard and mouse. | The pointer is the most interesting thing on the screen; your work is where they want to be. | The pointer is prey; the typing buddy sits on the window you're typing in. |
| oneko and its descendants (ANeko: "follows your finger") | A cat chases the pointer and naps when it stops. | Chase what moves, pounce when it stops. | Zip the pointer past a playful one: it runs after it along its ledge and pounces when you stop. |
| Shimeji ports ("pick them up and toss them, they climb back") | Pets roam on top of your apps, get thrown and come back. | Physical, forgiving play; they always find their way back. | Drag and throw (already), riding windows (already), leaping up onto the window you use. |
| Rive mascots (Dribbble "cursor interaction") | Idle and interactive states; the face follows the pointer; hover changes the pose. | Hover is an interaction a phone doesn't have. | Petting: move the pointer gently over one and it leans in with its eyes closed and hearts. A quick wiggle tickles. |
| Rusty's Retirement | A small world that keeps going while you work; asks for little attention, rewards glances. | Calm by default, small surprises when you look. | Typing along, a break sign after fifty busy minutes, a nap pile when you leave, hellos when you're back. |
| Desktop pets that grow (itch.io: "grows and shows new behaviours over days") | Long-term hooks. | Petting counts as care (pats, XP and the Care stats on the phone's Care page). | Each stroke is a pat on the Care page. |

## What a Mac can sense that a phone can't

- **The pointer, without a click**: where it is, how fast it moves, whether it rests on someone.
- **Typing and idleness**: seconds since the last key press and since any input, from macOS's own counters (no
  extra permission).
- **Your windows**: which one is in front, where it is (already used for ledges).

## The behaviours (Play.kt, Mac only)

1. **Petting.** Move the pointer gently over a floof: after a second or so it leans in with its eyes closed and
   hearts float up; it counts as a pat for Care. It stays put while you stroke it. A very fast wiggle tickles
   (giggle).
2. **The pointer is prey.** Zip the pointer past a playful, energetic or curious one (or any cat) close by: it
   runs after it along its ledge. Stop the pointer and it pounces, then looks proud. Never more than once every
   ten seconds, and each one waits a while before chasing again.
3. **Typing buddy.** Type for about half a minute and one comes over: it walks along its ledge if it has to, then
   leaps up onto the window you're typing in and types along, keeping its seat while you type. Stop for a few
   seconds and it stretches and goes back to its day.
4. **A break.** After fifty minutes of steady work, one holds up a little sign: "stretch?".
5. **Away and back.** Leave the Mac alone for four minutes: they gather and nap together. Touch it again and they
   stretch, and one says "hi again!".

Calm by default: everything has cool-downs, nothing happens while they're hidden, and the frame rate drops while
they nap.

## Engine additions (shared, used only by the Mac)

`idleSitter`, `walkRange`, `strollTo`, `steerTo`, `pounce`, `leapOnto` (a leap that makes a shelf their place for
a while) and `Pet.stayFor` (no wandering off and no meet-ups while it runs). With `stayFor` at zero the phone
behaves exactly as before.

## Next

Draping over the top of the front window with paws hanging over; peeking out of the notch; a little garden along
the Dock that grows over days; a second display.
