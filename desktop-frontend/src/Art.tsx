export function Logo() {
  return (
    <img src="./docbox.svg" width="32" height="32" alt="" draggable={false} />
  );
}

export function Cover({ name }: { name: string }) {
  const autumn = name === "kyoto",
    sea = name === "coast";
  const sky = autumn
    ? ["#ffb28a", "#ffe7bf"]
    : sea
      ? ["#66c5f1", "#e0faff"]
      : ["#a59ced", "#ffe2df"];
  return (
    <svg
      className="cover"
      viewBox="0 0 480 150"
      preserveAspectRatio="xMidYMid slice"
      aria-hidden
    >
      <defs>
        <linearGradient id={name} x2="0" y2="1">
          <stop stopColor={sky[0]} />
          <stop offset="1" stopColor={sky[1]} />
        </linearGradient>
      </defs>
      <path fill={"url(#" + name + ")"} d="M0 0H480V150H0z" />
      <circle cx={autumn ? 290 : 344} cy="52" r="28" fill="#fff7d9" />
      <path
        d="M0 46h79l-33 4h82l-40 4H0M480 28h-92l38 4h-82l66 4h70"
        fill="white"
        opacity=".56"
      />
      {sea ? (
        <>
          <path
            fill="#fff"
            opacity=".88"
            d="M0 68Q20 45 38 53Q38 18 83 40Q105 38 113 53Q155 56 165 68Z"
          />
          <path
            fill="#589db3"
            d="M0 60L90 73L114 69L187 84L260 85L310 79L420 84L480 72V100H0"
          />
          <path fill="#0c93bd" d="M0 86H480V150H0Z" />
          <path fill="#45c6ce" d="M0 106L480 95V150H0Z" />
          <path fill="#99e4dc" d="M0 120L340 125L480 115V150H0Z" />
          <path
            fill="#fffef5"
            d="M292 111l22-33v33zm26-24v24h11zm-28 27h41l-6 5h-29zM190 101l76-1-42 3zm164 6l120-1-87 3z"
          />
          <path fill="#245b6d" d="M0 59l85 17 47 24 17 20 50 10 32 20H0Z" />
          <path fill="#549765" d="M0 55l85 16 51 28-20 9-70-7 173 49H0Z" />
          <path fill="#d7e692" d="M0 55l85 14 57 30-67-19L0 77Z" />
          <path fill="#197276" d="M480 110l-61 10-70 30h131Z" />
        </>
      ) : (
        <>
          <path
            fill={autumn ? "#e49b83" : "#ac97d2"}
            d="M0 59L52 73L109 55L168 88L229 68L277 80L355 38L405 67L480 48V150H0Z"
          />
          <path
            fill={autumn ? "#b77376" : "#776bb3"}
            d="M0 79L117 96L177 72L258 103L357 82L387 91L480 53V150H0Z"
          />
          <path
            fill={autumn ? "#845067" : "#474481"}
            d="M0 76L107 101L192 99L290 122L440 80L480 75V150H0Z"
          />
          {autumn ? (
            <g fill="#4d3349">
              <path d="M168 19l3 24h-6zM164 37h8v99h-8z" />
              {[0, 1, 2, 3].map((i) => (
                <g
                  key={i}
                  transform={
                    "translate(168 " +
                    (36 + i * 20) +
                    ") scale(" +
                    (1 + i * 0.23) +
                    ")"
                  }
                >
                  <path d="M-30 10Q-13 10 0 0Q15 10 30 10L19 15H-19ZM-17 14H17V23H-17Z" />
                  <path
                    d="M-13 16H13V19H-13"
                    fill="#f8965b"
                    stroke="#632e37"
                    strokeWidth="1"
                    strokeDasharray="3 2"
                  />
                </g>
              ))}
              <path d="M0 97l70 12 44 18 63-10 108 33H0Z" />
              {[0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11].map((i) => (
                <circle
                  key={i}
                  cx={i < 6 ? i * 21 : 352 + (i - 6) * 26}
                  cy={i < 6 ? 94 + i * 11 : 147 - (i - 6) * 9}
                  r={30 + (i % 3) * 6}
                  fill={["#992d36", "#c63b2b", "#ec5c30", "#f78434"][i % 4]}
                />
              ))}
              <path
                d="M0 84Q65 103 130 150H0M480 94Q400 112 368 150H480"
                fill="#76243b"
              />
            </g>
          ) : (
            <path d="M0 116H480V150H0Z" fill="#b4b2ee" />
          )}
        </>
      )}
      <path
        d="M218 37l7 3 7-5m10-11 6 3 5-4m-47 1 4 2 5-4"
        fill="none"
        stroke="#3d5269"
        strokeWidth="2"
        strokeLinecap="round"
      />
    </svg>
  );
}
